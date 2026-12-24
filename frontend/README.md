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

`npm run build` writes static files to `dist/`. Serve them with a fallback to `index.html`, and proxy `/api/` on the
same host to the backend, keeping the original `Host` header.

The build contains a Content-Security-Policy. The server should add what a page cannot set itself:

```nginx
add_header Strict-Transport-Security "max-age=31536000; includeSubDomains" always;
add_header Content-Security-Policy "frame-ancestors 'none'" always;
add_header X-Content-Type-Options nosniff always;
client_max_body_size 2m;
limit_req_zone $binary_remote_addr zone=auth:10m rate=30r/m;   # http block; then in /api/v1/auth/:
limit_req zone=auth burst=20 nodelay;
```

## Good to know

- **Sign-in:** the access token stays in memory; the refresh token is in `localStorage`, which any script on the page
  could read. So load no third-party scripts, and keep the Content-Security-Policy strict.
- **Patient data** is never cached on the device; the service worker stores only the app's own files.
- **English letters only** in text that is printed: the PDF font has no Hindi, and the missing text would go unnoticed.
