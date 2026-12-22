import "dotenv/config";
import crypto from "node:crypto";
import os from "node:os";
import express, { type Request, type Response, type NextFunction } from "express";
import cors from "cors";
import {
  CopilotClient,
  RuntimeConnection,
  approveAll,
  type CopilotSession,
  type SessionEvent,
} from "@microsoft/copilot-sdk";

const HOST = process.env.HOST ?? "0.0.0.0";
const PORT = Number(process.env.PORT ?? "8787");
const BRIDGE_API_KEY = process.env.BRIDGE_API_KEY?.trim() || "";
const ALLOW_ALL_TOOLS = process.env.BRIDGE_ALLOW_ALL_TOOLS === "true";
const DEFAULT_MODEL = process.env.DEFAULT_MODEL ?? "gpt-4.1";

interface ManagedSession {
  id: string;
  title: string;
  model: string;
  repoContext?: string;
  createdAt: number;
  updatedAt: number;
  sdkSession: CopilotSession;
}

const app = express();
app.use(cors());
app.use(express.json({ limit: "2mb" }));

const COPILOT_CLI_PATH = process.env.COPILOT_CLI_PATH?.trim() || undefined;
const client = new CopilotClient({
  mode: "coding-agent",
  runtime: RuntimeConnection.forSpawnedStdio(COPILOT_CLI_PATH ? { path: COPILOT_CLI_PATH } : undefined),
});
let clientReady = false;
let startPromise: Promise<void> | null = null;
const sessions = new Map<string, ManagedSession>();

function paramString(value: string | string[] | undefined): string {
  return Array.isArray(value) ? (value[0] ?? "") : (value ?? "");
}

function requireAuth(req: Request, res: Response, next: NextFunction): void {
  if (!BRIDGE_API_KEY) {
    next();
    return;
  }
  const auth = req.header("authorization") ?? "";
  const token = auth.startsWith("Bearer ") ? auth.slice(7).trim() : "";
  if (token !== BRIDGE_API_KEY) {
    res.status(401).json({ error: "Unauthorized: invalid BRIDGE_API_KEY" });
    return;
  }
  next();
}

function sendSse(res: Response, event: string, data: unknown): void {
  res.write(`event: ${event}\n`);
  res.write(`data: ${JSON.stringify(data)}\n\n`);
}

async function ensureClientStarted(): Promise<void> {
  if (clientReady) return;
  if (!startPromise) {
    startPromise = client
      .start()
      .then(() => {
        clientReady = true;
      })
      .catch((err) => {
        clientReady = false;
        throw err;
      })
      .finally(() => {
        startPromise = null;
      });
  }
  await startPromise;
}

async function getOrCreateSession(opts: {
  sessionId?: string;
  model?: string;
  repoContext?: string;
  title?: string;
}): Promise<ManagedSession> {
  await ensureClientStarted();
  const requestedModel = opts.model?.trim() || DEFAULT_MODEL;

  if (opts.sessionId && sessions.has(opts.sessionId)) {
    const existing = sessions.get(opts.sessionId)!;
    if (requestedModel && existing.model !== requestedModel) {
      await existing.sdkSession.setModel(requestedModel);
      existing.model = requestedModel;
    }
    existing.updatedAt = Date.now();
    return existing;
  }

  const sessionConfig: Record<string, unknown> = {
    model: requestedModel,
    streaming: true,
    // onPermissionRequest is required by the Copilot SDK for every session.
    // Restrict tools by default unless BRIDGE_ALLOW_ALL_TOOLS=true is explicitly set.
    onPermissionRequest: ALLOW_ALL_TOOLS
      ? approveAll
      : async () => ({ kind: "denied-by-rules" as const }),
  };

  if (!ALLOW_ALL_TOOLS) {
    sessionConfig.availableTools = [];
  }

  const sdkSession = await client.createSession(
    sessionConfig as Parameters<CopilotClient["createSession"]>[0],
  );
  const id = opts.sessionId || crypto.randomUUID();
  const now = Date.now();
  const managed: ManagedSession = {
    id,
    title: opts.title?.trim() || "New conversation",
    model: requestedModel,
    repoContext: opts.repoContext,
    createdAt: now,
    updatedAt: now,
    sdkSession,
  };
  sessions.set(id, managed);
  return managed;
}

function listLocalIpv4Addresses(): string[] {
  const interfaces = os.networkInterfaces();
  const addrs: string[] = [];
  for (const entries of Object.values(interfaces)) {
    if (!entries) continue;
    for (const entry of entries) {
      if (entry.family === "IPv4" && !entry.internal) {
        addrs.push(entry.address);
      }
    }
  }
  return addrs;
}

app.get("/health", async (_req, res) => {
  try {
    await ensureClientStarted();
    const authStatus = await client.getAuthStatus();
    res.json({
      ok: true,
      sdk: "@microsoft/copilot-sdk",
      authenticated: authStatus.isAuthenticated,
      login: authStatus.login ?? null,
      authType: authStatus.authType ?? null,
      statusMessage: authStatus.statusMessage ?? null,
      allowAllTools: ALLOW_ALL_TOOLS,
      defaultModel: DEFAULT_MODEL,
      activeSessions: sessions.size,
    });
  } catch (err) {
    res.status(503).json({
      ok: false,
      error: err instanceof Error ? err.message : String(err),
    });
  }
});

app.get("/api/models", requireAuth, async (_req, res) => {
  try {
    await ensureClientStarted();
    const models = await client.listModels();
    res.json({
      models: models.map((m) => ({
        id: m.id,
        name: (m as { name?: string }).name ?? m.id,
      })),
    });
  } catch (err) {
    res.status(500).json({ error: err instanceof Error ? err.message : String(err) });
  }
});

app.get("/api/sessions", requireAuth, (_req, res) => {
  const list = [...sessions.values()]
    .sort((a, b) => b.updatedAt - a.updatedAt)
    .map(({ sdkSession: _sdk, ...rest }) => rest);
  res.json({ sessions: list });
});

app.post("/api/sessions", requireAuth, async (req, res) => {
  try {
    const { model, repoContext, title } = req.body ?? {};
    const managed = await getOrCreateSession({ model, repoContext, title });
    const { sdkSession: _sdk, ...meta } = managed;
    res.status(201).json(meta);
  } catch (err) {
    res.status(500).json({ error: err instanceof Error ? err.message : String(err) });
  }
});

app.delete("/api/sessions/:id", requireAuth, async (req, res) => {
  const id = paramString(req.params.id);
  const managed = sessions.get(id);
  if (!managed) {
    res.status(404).json({ error: "Session not found" });
    return;
  }
  sessions.delete(id);
  try {
    await managed.sdkSession.disconnect();
  } catch {
    // Best effort cleanup
  }
  res.json({ deleted: true, id });
});

app.post("/api/sessions/:id/abort", requireAuth, async (req, res) => {
  const id = paramString(req.params.id);
  const managed = sessions.get(id);
  if (!managed) {
    res.status(404).json({ error: "Session not found" });
    return;
  }
  try {
    await managed.sdkSession.abort();
    res.json({ aborted: true, id: managed.id });
  } catch (err) {
    res.status(500).json({ error: err instanceof Error ? err.message : String(err) });
  }
});

app.post("/api/sessions/:id/chat", requireAuth, async (req, res) => {
  const { prompt, model, repoContext, attachments } = (req.body ?? {}) as {
    prompt?: string;
    model?: string;
    repoContext?: string;
    attachments?: Array<{ name: string; content: string }>;
  };

  if (!prompt || !prompt.trim()) {
    res.status(400).json({ error: "prompt is required" });
    return;
  }

  let managed: ManagedSession;
  try {
    managed = await getOrCreateSession({
      sessionId: paramString(req.params.id),
      model,
      repoContext,
      title: prompt.trim().slice(0, 48),
    });
  } catch (err) {
    res.status(500).json({ error: err instanceof Error ? err.message : String(err) });
    return;
  }

  if (managed.title === "New conversation") {
    managed.title = prompt.trim().slice(0, 48);
  }
  if (repoContext) managed.repoContext = repoContext;
  managed.updatedAt = Date.now();

  res.setHeader("Content-Type", "text/event-stream; charset=utf-8");
  res.setHeader("Cache-Control", "no-cache, no-transform");
  res.setHeader("Connection", "keep-alive");
  res.flushHeaders?.();

  let fullPrompt = prompt.trim();
  const contextParts: string[] = [];
  if (repoContext?.trim()) {
    contextParts.push(`Repository context: ${repoContext.trim()}`);
  }
  if (Array.isArray(attachments) && attachments.length > 0) {
    for (const att of attachments) {
      contextParts.push(`Attached snippet (${att.name}):\n\`\`\`\n${att.content}\n\`\`\``);
    }
  }
  if (contextParts.length > 0) {
    fullPrompt = `${contextParts.join("\n\n")}\n\n${fullPrompt}`;
  }

  let closed = false;
  let receivedDelta = false;
  const finish = () => {
    if (closed) return;
    closed = true;
    unsubscribe?.();
    res.end();
  };

  const unsubscribe = managed.sdkSession.on((event: SessionEvent) => {
    if (closed) return;
    const data = (event as { data?: Record<string, unknown> }).data ?? {};

    switch (event.type) {
      case "assistant.message_delta": {
        const text = String(data.deltaContent ?? "");
        if (text.length > 0) {
          receivedDelta = true;
          sendSse(res, "delta", { text });
        }
        break;
      }
      case "assistant.message": {
        // Fallback if runtime sends complete message without streaming deltas
        if (!receivedDelta) {
          const content = String(data.content ?? "");
          if (content.length > 0) {
            sendSse(res, "delta", { text: content });
          }
        }
        break;
      }
      case "tool.execution_start":
        sendSse(res, "tool_start", {
          toolCallId: data.toolCallId ?? crypto.randomUUID(),
          toolName: data.toolName ?? "tool",
          arguments: data.arguments ?? null,
        });
        break;
      case "tool.execution_complete":
        sendSse(res, "tool_complete", {
          toolCallId: data.toolCallId ?? "",
          toolName: data.toolName ?? "tool",
          success: data.success ?? true,
          error: data.error ?? null,
        });
        break;
      case "session.task_complete":
        sendSse(res, "task_complete", { summary: data.summary ?? "" });
        break;
      case "session.error":
        sendSse(res, "error", { message: String(data.message ?? "Unknown session error") });
        finish();
        break;
      case "session.idle":
        sendSse(res, "done", { aborted: Boolean(data.aborted) });
        finish();
        break;
      default:
        break;
    }
  });

  req.on("close", () => {
    finish();
  });

  try {
    sendSse(res, "start", { sessionId: managed.id, model: managed.model });
    await managed.sdkSession.send({ prompt: fullPrompt });
  } catch (err) {
    sendSse(res, "error", { message: err instanceof Error ? err.message : String(err) });
    finish();
  }
});

const server = app.listen(PORT, HOST, () => {
  console.log(`Copilot Android Bridge listening on http://${HOST}:${PORT}`);
  console.log(`  Android Emulator URL: http://10.0.2.2:${PORT}`);
  for (const ip of listLocalIpv4Addresses()) {
    console.log(`  LAN / Tailscale URL:  http://${ip}:${PORT}`);
  }
  console.log(`Tool auto-approval (BRIDGE_ALLOW_ALL_TOOLS): ${ALLOW_ALL_TOOLS}`);
  console.log(`Bearer auth enabled: ${Boolean(BRIDGE_API_KEY)}`);
});

async function shutdown() {
  console.log("\nShutting down bridge...");
  server.close();
  for (const managed of sessions.values()) {
    try {
      await managed.sdkSession.disconnect();
    } catch {
      // ignore
    }
  }
  sessions.clear();
  if (clientReady) {
    try {
      await client.stop();
    } catch {
      // ignore
    }
  }
  process.exit(0);
}

process.on("SIGINT", shutdown);
process.on("SIGTERM", shutdown);
