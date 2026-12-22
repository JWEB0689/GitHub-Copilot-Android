package com.weber.copilot.data.remote

import com.weber.copilot.data.model.BridgeHealth
import com.weber.copilot.data.model.ModelOption
import com.weber.copilot.data.model.SnippetAttachment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

sealed class StreamEvent {
    data class Start(val sessionId: String, val model: String) : StreamEvent()
    data class Delta(val text: String) : StreamEvent()
    data class ToolStart(val toolCallId: String, val toolName: String, val argsJson: String?) : StreamEvent()
    data class ToolComplete(val toolCallId: String, val toolName: String, val success: Boolean, val error: String?) : StreamEvent()
    data class TaskComplete(val summary: String) : StreamEvent()
    data class Error(val message: String) : StreamEvent()
    data class Done(val aborted: Boolean) : StreamEvent()
}

class CopilotBridgeClient {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS) // Keep SSE stream open
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun Request.Builder.withAuth(apiKey: String): Request.Builder {
        if (apiKey.isNotBlank()) {
            header("Authorization", "Bearer $apiKey")
        }
        return this
    }

    suspend fun checkHealth(baseUrl: String, apiKey: String): BridgeHealth = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/health")
                .withAuth(apiKey)
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext BridgeHealth(
                        ok = false,
                        error = "HTTP ${response.code}: ${body.ifBlank { response.message }}"
                    )
                }
                val json = JSONObject(body)
                BridgeHealth(
                    ok = json.optBoolean("ok", false),
                    authenticated = json.optBoolean("authenticated", false),
                    login = json.optString("login").takeIf { it.isNotBlank() && it != "null" },
                    statusMessage = json.optString("statusMessage").takeIf { it.isNotBlank() && it != "null" },
                    allowAllTools = json.optBoolean("allowAllTools", false),
                    defaultModel = json.optString("defaultModel").takeIf { it.isNotBlank() && it != "null" },
                    error = json.optString("error").takeIf { it.isNotBlank() && it != "null" }
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            BridgeHealth(ok = false, error = e.message ?: "Connection failed")
        }
    }

    suspend fun listModels(baseUrl: String, apiKey: String): Result<List<ModelOption>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url("${baseUrl.trimEnd('/')}/api/models")
                    .withAuth(apiKey)
                    .get()
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) error("HTTP ${response.code}: $body")
                    val arr = JSONObject(body).optJSONArray("models") ?: JSONArray()
                    buildList {
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            add(
                                ModelOption(
                                    id = obj.getString("id"),
                                    name = obj.optString("name", obj.getString("id"))
                                )
                            )
                        }
                    }
                }
            }
        }

    suspend fun abortSession(baseUrl: String, apiKey: String, sessionId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url("${baseUrl.trimEnd('/')}/api/sessions/$sessionId/abort")
                    .withAuth(apiKey)
                    .post("{}".toRequestBody(jsonMediaType))
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) error("HTTP ${response.code}")
                }
            }
        }

    suspend fun deleteSession(baseUrl: String, apiKey: String, sessionId: String) =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url("${baseUrl.trimEnd('/')}/api/sessions/$sessionId")
                    .withAuth(apiKey)
                    .delete()
                    .build()
                httpClient.newCall(request).execute().close()
            }
        }

    suspend fun streamChat(
        baseUrl: String,
        apiKey: String,
        sessionId: String,
        prompt: String,
        model: String,
        repoContext: String?,
        attachments: List<SnippetAttachment>,
        onEvent: (StreamEvent) -> Unit
    ) = withContext(Dispatchers.IO) {
        try {
            val attachmentsArray = JSONArray().apply {
                attachments.forEach { att ->
                    put(JSONObject().put("name", att.name).put("content", att.content))
                }
            }
            val payload = JSONObject().apply {
                put("prompt", prompt)
                put("model", model)
                if (!repoContext.isNullOrBlank()) put("repoContext", repoContext)
                if (attachments.isNotEmpty()) put("attachments", attachmentsArray)
            }

            val request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/api/sessions/$sessionId/chat")
                .withAuth(apiKey)
                .header("Accept", "text/event-stream")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errBody = response.body?.string().orEmpty()
                    onEvent(StreamEvent.Error("HTTP ${response.code}: ${errBody.ifBlank { response.message }}"))
                    return@withContext
                }

                val stream = response.body?.byteStream() ?: run {
                    onEvent(StreamEvent.Error("Empty response stream"))
                    return@withContext
                }

                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                    var eventName = "message"
                    val dataBuilder = StringBuilder()

                    while (true) {
                        val line = reader.readLine() ?: break
                        when {
                            line.startsWith("event:") -> eventName = line.removePrefix("event:").trim()
                            line.startsWith("data:") -> {
                                if (dataBuilder.isNotEmpty()) dataBuilder.append('\n')
                                dataBuilder.append(line.removePrefix("data:").trim())
                            }
                            line.isEmpty() -> {
                                if (dataBuilder.isNotEmpty()) {
                                    parseSseEvent(eventName, dataBuilder.toString())?.let(onEvent)
                                    dataBuilder.clear()
                                    eventName = "message"
                                }
                            }
                        }
                    }
                    if (dataBuilder.isNotEmpty()) {
                        parseSseEvent(eventName, dataBuilder.toString())?.let(onEvent)
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            onEvent(StreamEvent.Error(e.message ?: "Connection to bridge failed"))
        }
    }

    companion object {
        fun parseSseEvent(event: String, raw: String): StreamEvent? {
            val json = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
            return when (event) {
                "start" -> StreamEvent.Start(
                    sessionId = json.optString("sessionId"),
                    model = json.optString("model")
                )
                "delta" -> StreamEvent.Delta(json.optString("text"))
                "tool_start" -> StreamEvent.ToolStart(
                    toolCallId = json.optString("toolCallId"),
                    toolName = json.optString("toolName", "tool"),
                    argsJson = json.opt("arguments")?.toString()?.takeIf { it != "null" }
                )
                "tool_complete" -> StreamEvent.ToolComplete(
                    toolCallId = json.optString("toolCallId"),
                    toolName = json.optString("toolName", "tool"),
                    success = json.optBoolean("success", true),
                    error = json.optString("error").takeIf { it.isNotBlank() && it != "null" }
                )
                "task_complete" -> StreamEvent.TaskComplete(json.optString("summary"))
                "error" -> StreamEvent.Error(json.optString("message", "Stream error"))
                "done" -> StreamEvent.Done(json.optBoolean("aborted", false))
                else -> null
            }
        }
    }
}
