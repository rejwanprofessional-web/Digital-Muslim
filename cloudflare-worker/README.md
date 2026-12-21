# Digital Muslim Quran API Worker

This Cloudflare Worker is a narrow, read-only proxy for Quran Foundation Content API. It keeps the confidential OAuth client secret on the server.

## Cloudflare Worker secrets

In Worker Settings → Variables and Secrets, add these as **Secrets**:

- `QF_CLIENT_ID`: the Client ID from the Quran Foundation Backend/server app.
- `QF_CLIENT_SECRET`: the one-time Client Secret from that app.

The non-secret variables in `wrangler.toml` are:

- `QF_ENV=production`
- `QF_SCOPE=content.quran.read`

Use the exact Content scope shown for the app in Developer Console. If its granted scope is `content`, set `QF_SCOPE=content` instead.

## Routes

- `GET /` health/status only
- `GET /quran/chapters`
- `GET /quran/verses/by_chapter/{1-114}?fields=text_indopak_nastaleeq&per_page=300&page=1`
- `GET /quran/verses/by_juz/{1-30}?fields=text_indopak_nastaleeq&per_page=300&page=1`

Only these read-only routes are allowed. The Worker does not expose a generic URL proxy or accept writes.

## Deploy

Connect the `Digital-Muslim` GitHub repository to this Worker using Cloudflare Workers Builds and set the root directory to `cloudflare-worker`. Build command can be left empty; deploy command: `npx wrangler deploy`.

Never commit credentials to GitHub and never put the Client Secret in the Android app.
