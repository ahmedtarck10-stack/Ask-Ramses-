const { onRequest } = require("firebase-functions/v2/https");
const { defineSecret } = require("firebase-functions/params");
const admin = require("firebase-admin");

if (!admin.apps.length) {
  admin.initializeApp();
}

const geminiApiKey = defineSecret("GEMINI_API_KEY");

const ALLOWED_OAUTH_CLIENT_IDS = new Set([
  "924551835299-rubaodit7musrc2e0eb3262a67due7to.apps.googleusercontent.com",
  "366913479356-6t4sao7uvq8p57nivgjddghnods4di3m.apps.googleusercontent.com"
]);

const ALLOWED_MODELS = new Map([
  ["gemini-4-hydrogen", "gemini-2.5-flash"],
  ["gemini-3.1-flash-lite", "gemini-2.5-flash"],
  ["gemini-3.8-flash", "gemini-2.5-flash"],
  ["gemini-2.5-flash", "gemini-2.5-flash"]
]);

const ALLOWED_ORIGIN_REGEXES = [
  /^https:\/\/ahmedtarck10-stack\.github\.io$/i,
  /^https:\/\/gen-lang-client-0341227885\.(web\.app|firebaseapp\.com)$/i,
  /^https:\/\/project-27288ba6-433e-4f10-9c9\.(web\.app|firebaseapp\.com)$/i,
  /^https:\/\/[a-z0-9-]+\.(europe-west2|us-central1|a)\.run\.app$/i,
  /^https:\/\/[a-z0-9-]+\.netlify\.app$/i,
  /^http:\/\/(localhost|127\.0\.0\.1)(:\d+)?$/i
];

function applyCorsHeaders(req, res) {
  const origin = req.headers.origin;
  if (!origin) return true;
  if (origin === "null") {
    res.setHeader("Access-Control-Allow-Origin", "null");
    res.setHeader("Vary", "Origin");
    res.setHeader("Access-Control-Allow-Methods", "POST, OPTIONS");
    res.setHeader("Access-Control-Allow-Headers", "Content-Type, Authorization");
    return true;
  }
  const allowed = ALLOWED_ORIGIN_REGEXES.some((rx) => rx.test(origin));
  if (!allowed) return false;
  res.setHeader("Access-Control-Allow-Origin", origin);
  res.setHeader("Vary", "Origin");
  res.setHeader("Access-Control-Allow-Methods", "POST, OPTIONS");
  res.setHeader("Access-Control-Allow-Headers", "Content-Type, Authorization");
  return true;
}

async function verifyCallerAuth(req) {
  const authHeader = String(req.headers.authorization || "");
  if (!authHeader.startsWith("Bearer ")) {
    return null;
  }
  const token = authHeader.slice(7).trim();
  if (!token || token.length < 20 || token.length > 4096) {
    return null;
  }

  // 1. Verify Firebase ID Token first
  try {
    const decoded = await admin.auth().verifyIdToken(token);
    if (decoded && decoded.uid) {
      return { uid: decoded.uid, email: decoded.email || "", provider: "firebase" };
    }
  } catch (_) {}

  // 2. Verify Google OAuth 2.0 Access Token or ID Token scoped to this app's OAuth client
  try {
    const isJwt = token.split(".").length === 3;
    const paramName = isJwt ? "id_token" : "access_token";
    const infoRes = await fetch(
      `https://oauth2.googleapis.com/tokeninfo?${paramName}=${encodeURIComponent(token)}`
    );
    if (!infoRes.ok) return null;
    const info = await infoRes.json();
    const clientMatch =
      ALLOWED_OAUTH_CLIENT_IDS.has(info.aud) || ALLOWED_OAUTH_CLIENT_IDS.has(info.azp);
    const expSec = Number(info.exp || 0);
    if (!clientMatch || (expSec && expSec * 1000 < Date.now())) {
      return null;
    }
    if (info.email_verified !== "true" && info.email_verified !== true) {
      return null;
    }
    return {
      uid: info.sub || info.email || "oauth_user",
      email: info.email || "",
      provider: "google_oauth"
    };
  } catch (_) {
    return null;
  }
}

/**
 * HTTPS Authenticated Streaming Proxy for Ask Ramses Web
 * Deploy with:
 *   firebase functions:secrets:set GEMINI_API_KEY
 *   firebase deploy --only functions
 */
exports.geminiProxy = onRequest(
  {
    region: "us-central1",
    cors: false,
    secrets: [geminiApiKey],
    maxInstances: 10
  },
  async (req, res) => {
    if (!applyCorsHeaders(req, res)) {
      res.status(403).json({ error: "Origin not permitted" });
      return;
    }
    if (req.method === "OPTIONS") {
      res.status(204).send("");
      return;
    }
    if (req.method !== "POST") {
      res.status(405).json({ error: "Method Not Allowed" });
      return;
    }

    const caller = await verifyCallerAuth(req);
    if (!caller) {
      res.status(401).json({ error: "Google OAuth authentication required." });
      return;
    }

    const key = geminiApiKey.value();
    if (!key) {
      res.status(503).json({ error: "GEMINI_API_KEY secret not configured on Firebase Functions." });
      return;
    }

    const body = req.body && typeof req.body === "object" ? req.body : {};
    const requestedModel = String(body.model || "gemini-3.1-flash-lite").trim();
    const fallbackModel = ALLOWED_MODELS.get(requestedModel);
    if (!fallbackModel) {
      res.status(400).json({ error: "Unsupported AI model requested." });
      return;
    }

    const payload = body.payload;
    if (!payload || typeof payload !== "object" || !Array.isArray(payload.contents) || payload.contents.length === 0 || payload.contents.length > 24) {
      res.status(400).json({ error: "Invalid request payload structure." });
      return;
    }
    const serializedPayload = JSON.stringify(payload);
    if (serializedPayload.length > 6 * 1024 * 1024) {
      res.status(413).json({ error: "Request payload too large." });
      return;
    }

    const callUpstream = async (targetModel, streaming = true) => {
      const action = streaming ? "streamGenerateContent?alt=sse" : "generateContent";
      const upstreamUrl =
        `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(targetModel)}:${action}`;
      return fetch(upstreamUrl, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "x-goog-api-key": key
        },
        body: serializedPayload
      });
    };

    try {
      const targetModel = fallbackModel || requestedModel;
      let upstream = await callUpstream(targetModel, true);
      if (upstream.status === 404 && targetModel !== "gemini-2.5-flash") {
        upstream = await callUpstream("gemini-2.5-flash", true);
      }

      if ((!upstream.ok || !upstream.body) && upstream.status >= 500) {
        const nonStreamRes = await callUpstream(targetModel, false);
        if (nonStreamRes.ok) {
          const jsonText = await nonStreamRes.text();
          res.setHeader("Content-Type", "text/event-stream; charset=utf-8");
          res.setHeader("Cache-Control", "no-cache, no-transform");
          res.write(`data: ${jsonText}\n\n`);
          res.end();
          return;
        }
      }

      if (!upstream.ok || !upstream.body) {
        res.status(upstream.status || 502).json({ error: `Upstream service error (${upstream.status})` });
        return;
      }

      res.setHeader("Content-Type", "text/event-stream; charset=utf-8");
      res.setHeader("Cache-Control", "no-cache, no-transform");
      res.setHeader("Connection", "keep-alive");

      const reader = upstream.body.getReader();
      while (true) {
        const { value, done } = await reader.read();
        if (done) break;
        res.write(Buffer.from(value));
      }
      res.end();
    } catch (_) {
      if (!res.headersSent) {
        res.status(500).json({ error: "Encrypted proxy request failed." });
      } else {
        res.end();
      }
    }
  }
);
