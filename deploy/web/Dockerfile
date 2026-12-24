# The portal's files and the HTTPS server in front of the backend.
# Build with: docker build -f deploy/web/Dockerfile --build-context deploy=deploy/web frontend
FROM node:24-alpine AS portal
WORKDIR /src
COPY package.json package-lock.json ./
RUN npm ci --ignore-scripts
COPY . .
RUN npm run build

FROM caddy:2.11.9-builder-alpine AS caddy
RUN xcaddy build v2.11.9 --with github.com/mholt/caddy-ratelimit@5625512f24f6f59d6f64fb3aafe5eecff0b286db

FROM caddy:2.11.9-alpine
COPY --from=caddy /usr/bin/caddy /usr/bin/caddy
COPY --from=deploy Caddyfile /etc/caddy/Caddyfile
COPY --from=portal /src/dist /srv
