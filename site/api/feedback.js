"use strict";

/* Receives a suggestion or bug report from the site and opens an issue on the Ensaia repository.
   Needs a GitHub token with "Issues: write" on littlerogger/ensaia in the FEEDBACK_TOKEN environment
   variable; without it the answer is 503 and the page opens GitHub with the message filled in instead. */

const REPO = "littlerogger/ensaia";
const KINDS = { idea: "Sugestão", bug: "Erro" };
const recent = new Map(); // ip -> list of send times, per running instance

function send(res, status, body) {
  res.statusCode = status;
  res.setHeader("Content-Type", "application/json; charset=utf-8");
  res.setHeader("Cache-Control", "no-store");
  res.end(JSON.stringify(body));
}

async function readJson(req) {
  if (req.body && typeof req.body === "object") return req.body;
  if (typeof req.body === "string") return JSON.parse(req.body);
  let raw = "";
  for await (const chunk of req) {
    raw += chunk;
    if (raw.length > 20000) throw new Error("too large");
  }
  return JSON.parse(raw || "{}");
}

function tooMany(ip) {
  const now = Date.now(), hour = 3600 * 1000;
  const list = (recent.get(ip) || []).filter((t) => now - t < hour);
  if (list.length >= 5) return true;
  list.push(now);
  recent.set(ip, list);
  return false;
}

module.exports = async function handler(req, res) {
  if (req.method !== "POST") {
    res.setHeader("Allow", "POST");
    return send(res, 405, { error: "method_not_allowed" });
  }
  let data;
  try {
    data = await readJson(req);
  } catch (e) {
    return send(res, 400, { error: "bad_request" });
  }
  const message = String(data.message || "").trim();
  const kind = KINDS[data.kind] ? data.kind : "idea";
  // Bots fill the hidden field; answer as if it worked.
  if (data.website) return send(res, 200, { ok: true });
  if (message.length < 5 || message.length > 4000) return send(res, 400, { error: "length" });

  const token = process.env.FEEDBACK_TOKEN;
  if (!token) return send(res, 503, { error: "not_configured" });

  const ip = String(req.headers["x-forwarded-for"] || "").split(",")[0].trim() || "?";
  if (tooMany(ip)) return send(res, 429, { error: "too_many" });

  const firstLine = message.split("\n")[0].replace(/\s+/g, " ").slice(0, 70);
  const lang = ["pt", "en", "es"].includes(data.lang) ? data.lang : "?";
  const body =
    message +
    "\n\n---\n" +
    `Enviado pelo site (${KINDS[kind]}, idioma ${lang})` +
    (data.agent ? `\nNavegador: ${String(data.agent).slice(0, 200)}` : "");

  try {
    const r = await fetch(`https://api.github.com/repos/${REPO}/issues`, {
      method: "POST",
      headers: {
        Accept: "application/vnd.github+json",
        Authorization: `Bearer ${token}`,
        "User-Agent": "ensaia-site",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ title: `[Site] ${KINDS[kind]}: ${firstLine}`, body }),
      signal: AbortSignal.timeout ? AbortSignal.timeout(10000) : undefined,
    });
    if (!r.ok) throw new Error(`github ${r.status}`);
    const issue = await r.json();
    return send(res, 200, { ok: true, url: issue.html_url });
  } catch (e) {
    return send(res, 502, { error: "upstream" });
  }
};
