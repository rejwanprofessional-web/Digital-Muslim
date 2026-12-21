let cachedToken = null;
let tokenExpiresAt = 0;
let tokenPromise = null;

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, OPTIONS",
  "Access-Control-Allow-Headers": "Accept, Content-Type",
  "Access-Control-Max-Age": "86400",
};

function json(data, status = 200, extra = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "Content-Type": "application/json; charset=utf-8", ...CORS_HEADERS, ...extra },
  });
}

function allowedPath(path) {
  if (path === "/quran/chapters") return true;
  if (/^\/quran\/verses\/(by_chapter|by_juz)\/\d+$/.test(path)) {
    const n = Number(path.split("/").at(-1));
    return path.includes("by_chapter") ? n >= 1 && n <= 114 : n >= 1 && n <= 30;
  }
  if (/^\/quran\/verses\/by_key\/\d+:\d+$/.test(path)) return true;
  return false;
}

async function getAccessToken(env) {
  if (cachedToken && tokenExpiresAt > Date.now() + 30_000) return cachedToken;
  if (tokenPromise) return tokenPromise;

  tokenPromise = (async () => {
    const clientId = env.QF_CLIENT_ID;
    const clientSecret = env.QF_CLIENT_SECRET;
    if (!clientId || !clientSecret) throw new Error("Worker credentials are not configured");

    const authBase = env.QF_ENV === "prelive"
      ? "https://prelive-oauth2.quran.foundation"
      : "https://oauth2.quran.foundation";
    const scope = env.QF_SCOPE || "content.quran.read";
    const basic = btoa(unescape(encodeURIComponent(clientId + ":" + clientSecret)));

    const response = await fetch(authBase + "/oauth2/token", {
      method: "POST",
      headers: {
        "Authorization": "Basic " + basic,
        "Content-Type": "application/x-www-form-urlencoded",
        "Accept": "application/json",
      },
      body: new URLSearchParams({ grant_type: "client_credentials", scope }),
    });
    if (!response.ok) {
      const detail = await response.text();
      throw new Error("Quran Foundation token request failed (" + response.status + "): " + detail.slice(0, 300));
    }
    const payload = await response.json();
    if (!payload.access_token) throw new Error("Token response did not contain an access token");
    cachedToken = payload.access_token;
    tokenExpiresAt = Date.now() + Math.max(60, Number(payload.expires_in || 3600)) * 1000;
    return cachedToken;
  })();

  try {
    return await tokenPromise;
  } finally {
    tokenPromise = null;
  }
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: CORS_HEADERS });
    if (request.method !== "GET") return json({ error: "Method not allowed" }, 405);

    if (url.pathname === "/") {
      return json({
        service: "Digital Muslim Quran API",
        status: "ready",
        routes: ["/quran/chapters", "/quran/verses/by_chapter/{1-114}", "/quran/verses/by_juz/{1-30}"],
      });
    }

    if (!allowedPath(url.pathname)) return json({ error: "Route not allowed" }, 404);

    try {
      const token = await getAccessToken(env);
      const apiBase = env.QF_ENV === "prelive"
        ? "https://apis-prelive.quran.foundation"
        : "https://apis.quran.foundation";
      const upstreamUrl = new URL("/content/api/v4" + url.pathname.replace(/^\/quran/, ""), apiBase);
      for (const [key, value] of url.searchParams) upstreamUrl.searchParams.append(key, value);

      const upstream = await fetch(upstreamUrl.toString(), {
        headers: {
          "x-auth-token": token,
          "x-client-id": env.QF_CLIENT_ID,
          "Accept": "application/json",
        },
      });
      const body = await upstream.text();
      return new Response(body, {
        status: upstream.status,
        headers: {
          "Content-Type": upstream.headers.get("Content-Type") || "application/json; charset=utf-8",
          "Cache-Control": "public, max-age=3600",
          ...CORS_HEADERS,
        },
      });
    } catch (error) {
      return json({ error: "Quran API request failed", detail: String(error.message || error) }, 502);
    }
  },
};
