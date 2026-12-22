import assert from "node:assert/strict";
import { spawn } from "node:child_process";

const PORT = 18787;
const API_KEY = "test-bridge-secret";
const BASE_URL = `http://127.0.0.1:${PORT}`;

const child = spawn(process.execPath, ["dist/server.js"], {
  env: { ...process.env, PORT: String(PORT), BRIDGE_API_KEY: API_KEY },
  stdio: ["ignore", "pipe", "pipe"],
});

async function waitForReady() {
  for (let i = 0; i < 30; i++) {
    try {
      const res = await fetch(`${BASE_URL}/health`);
      if (res.status === 200 || res.status === 503) return res;
    } catch {
      // retry
    }
    await new Promise((r) => setTimeout(r, 300));
  }
  throw new Error("Bridge server did not start within 9s");
}

try {
  const healthRes = await waitForReady();
  assert.equal(healthRes.status, 200, "Expected /health HTTP 200");
  const health = await healthRes.json();
  assert.equal(health.ok, true);
  assert.equal(health.sdk, "@microsoft/copilot-sdk");
  console.log("PASS /health:", JSON.stringify(health));

  // Verify auth rejection without Bearer token
  const unauthRes = await fetch(`${BASE_URL}/api/sessions`);
  assert.equal(unauthRes.status, 401, "Expected 401 when BRIDGE_API_KEY missing");
  console.log("PASS auth guard (401 without key)");

  // Verify authorized /api/sessions
  const sessionsRes = await fetch(`${BASE_URL}/api/sessions`, {
    headers: { Authorization: `Bearer ${API_KEY}` },
  });
  assert.equal(sessionsRes.status, 200);
  const sessionsBody = await sessionsRes.json();
  assert.ok(Array.isArray(sessionsBody.sessions));
  console.log("PASS /api/sessions authorized");

  // Verify prompt validation
  const badChat = await fetch(`${BASE_URL}/api/sessions/test-1/chat`, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${API_KEY}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ prompt: "   " }),
  });
  assert.equal(badChat.status, 400);
  console.log("PASS /api/sessions/:id/chat validates blank prompt (400)");

  // Verify 404 on deleting nonexistent session
  const delRes = await fetch(`${BASE_URL}/api/sessions/nonexistent`, {
    method: "DELETE",
    headers: { Authorization: `Bearer ${API_KEY}` },
  });
  assert.equal(delRes.status, 404);
  console.log("PASS DELETE /api/sessions/:id 404 handling");

  console.log("ALL BRIDGE SMOKE TESTS PASSED");
} finally {
  child.kill();
}
