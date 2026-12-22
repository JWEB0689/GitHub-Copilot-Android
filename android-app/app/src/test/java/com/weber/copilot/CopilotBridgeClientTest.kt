package com.weber.copilot

import com.weber.copilot.data.remote.CopilotBridgeClient
import com.weber.copilot.data.remote.StreamEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CopilotBridgeClientTest {

    @Test
    fun parseSseEvent_parsesAllBridgeEventTypes() {
        assertEquals(
            StreamEvent.Start("sess-1", "gpt-4.1"),
            CopilotBridgeClient.parseSseEvent("start", """{"sessionId":"sess-1","model":"gpt-4.1"}""")
        )
        assertEquals(
            StreamEvent.Delta("Hello "),
            CopilotBridgeClient.parseSseEvent("delta", """{"text":"Hello "}""")
        )
        assertEquals(
            StreamEvent.ToolStart("tc-1", "read_file", """{"path":"README.md"}"""),
            CopilotBridgeClient.parseSseEvent(
                "tool_start",
                """{"toolCallId":"tc-1","toolName":"read_file","arguments":{"path":"README.md"}}"""
            )
        )
        assertEquals(
            StreamEvent.ToolComplete("tc-1", "read_file", true, null),
            CopilotBridgeClient.parseSseEvent(
                "tool_complete",
                """{"toolCallId":"tc-1","toolName":"read_file","success":true,"error":null}"""
            )
        )
        assertEquals(
            StreamEvent.TaskComplete("All done"),
            CopilotBridgeClient.parseSseEvent("task_complete", """{"summary":"All done"}""")
        )
        assertEquals(
            StreamEvent.Error("Not authenticated"),
            CopilotBridgeClient.parseSseEvent("error", """{"message":"Not authenticated"}""")
        )
        assertEquals(
            StreamEvent.Done(aborted = false),
            CopilotBridgeClient.parseSseEvent("done", """{"aborted":false}""")
        )
        assertNull(CopilotBridgeClient.parseSseEvent("unknown", """{}"""))
    }
}
