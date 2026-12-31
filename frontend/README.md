# Clinic Portal: doctor portal

React + TypeScript (Vite). Works on phones and can be installed as an app.

## Run locally

Start the backend first (see `../backend/README.md`), then:

```bash
npm install
npm run dev        # http://localhost:5173
```

Sign in as the super admin (see the backend README) to add a clinic, then as its admin to add doctors and
receptionists. Set `API_URL` if the backend is not on http://localhost:8080.

## Test

```bash
npm run lint && npm test

# browser tests against the real backend, on desktop and phone sizes
(cd ../backend && mvn package) && npx playwright install chromium
npm run e2e:backend     # terminal 1: throwaway backend and services on their own ports
npm run e2e             # terminal 2
```

## Deploy

See [`deploy/README.md`](../deploy/README.md) for AWS. For another host: `npm run build` writes static files to `dist/`.
Serve them with a fallback to `index.html`, proxy `/api/` on the same host to the backend, keep the original `Host`
header, and take over the security headers and the sign-in limit from `deploy/web/Caddyfile`.

## Good to know

- **Sign-in:** the access token stays in memory; the refresh token is in `localStorage`, which any script on the page
  could read. So load no third-party scripts, and keep the Content-Security-Policy strict.
- **Inactivity:** 10 minutes without mouse, keyboard or touch sign out all tabs (`src/lib/idle.ts`). The server's
  `refresh-token-ttl` must stay longer than that.
- **Patient data** is never cached on the device; the service worker stores only the app's own files.
- **English letters only** in text that is printed: the PDF font has no Hindi, and the missing text would go unnoticed.
