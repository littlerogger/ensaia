"use strict";

const UPSTREAM = "https://api.github.com/repos/littlerogger/ensaia/releases/latest";
const FALLBACK_URL = "https://github.com/littlerogger/ensaia/releases/latest";

module.exports = async function handler(req, res) {
  if (req.method !== "GET" && req.method !== "HEAD") {
    res.statusCode = 405;
    res.setHeader("Allow", "GET, HEAD");
    res.setHeader("Content-Type", "application/json; charset=utf-8");
    res.setHeader("Cache-Control", "no-store");
    res.end(JSON.stringify({ error: "method_not_allowed" }));
    return;
  }

  try {
    const headers = {
      Accept: "application/vnd.github+json",
      "User-Agent": "ensaia-site",
    };
    if (process.env.GITHUB_TOKEN) {
      headers.Authorization = `Bearer ${process.env.GITHUB_TOKEN}`;
    }

    const upstream = await fetch(UPSTREAM, {
      headers,
      signal: typeof AbortSignal !== "undefined" && AbortSignal.timeout ? AbortSignal.timeout(8000) : undefined,
    });
    if (!upstream.ok) {
      throw new Error(`upstream status ${upstream.status}`);
    }

    const rel = await upstream.json();
    const assets = Array.isArray(rel && rel.assets) ? rel.assets : [];
    const winAsset = assets.find((a) => a && typeof a.name === "string" && /\.exe$/i.test(a.name));
    const androidAsset = assets.find((a) => a && typeof a.name === "string" && /\.apk$/i.test(a.name));

    const payload = {
      version: String((rel && rel.tag_name) || "").replace(/^v/, ""),
      win: (winAsset && winAsset.browser_download_url) || null,
      android: (androidAsset && androidAsset.browser_download_url) || null,
      url: (rel && rel.html_url) || FALLBACK_URL,
    };

    res.statusCode = 200;
    res.setHeader("Content-Type", "application/json; charset=utf-8");
    res.setHeader("Cache-Control", "public, max-age=300, s-maxage=900, stale-while-revalidate=86400");
    res.end(req.method === "HEAD" ? "" : JSON.stringify(payload));
  } catch (_err) {
    res.statusCode = 502;
    res.setHeader("Content-Type", "application/json; charset=utf-8");
    res.setHeader("Cache-Control", "no-store");
    res.end(req.method === "HEAD" ? "" : JSON.stringify({ error: "upstream_failed" }));
  }
};
