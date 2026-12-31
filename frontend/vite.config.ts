import react from '@vitejs/plugin-react'
import type { Plugin } from 'vite'
import { VitePWA } from 'vite-plugin-pwa'
import { defineConfig } from 'vitest/config'

// The browser only talks to this origin; in production Nginx does the same proxying.
// The Host header must stay as it is, or the backend takes every call for a cross-origin one.
const proxy = { '/api': { target: process.env.API_URL ?? 'http://localhost:8080', changeOrigin: false } }

// Prescriptions and other files, for a phone on the same Wi-Fi: it can reach this server, but not the storage behind it.
// The links are signed for the address in S3_PUBLIC_ENDPOINT, so the Host header must stay as it is here too.
const files = { '/medconnect/': { target: 'http://localhost:9000', changeOrigin: false } }

// Only the app's own scripts may run, and they may only talk to this origin: injected code could otherwise
// steal the login. Not in development, where Vite itself injects inline scripts.
const CSP = "default-src 'self'; img-src 'self' data:; object-src 'none'; base-uri 'none'; form-action 'self'"
const contentSecurityPolicy: Plugin = {
  name: 'content-security-policy',
  apply: 'build',
  transformIndexHtml: () => [
    { tag: 'meta', attrs: { 'http-equiv': 'Content-Security-Policy', content: CSP }, injectTo: 'head-prepend' },
  ],
}

export default defineConfig({
  plugins: [
    react(),
    contentSecurityPolicy,
    VitePWA({
      registerType: 'autoUpdate',
      // the plain script never reloads an open page, so an update cannot wipe a half-written visit
      injectRegister: 'script-defer',
      // only the app's own files are cached; patient data is never written to the device
      workbox: { navigateFallbackDenylist: [/^\/api\//] },
      manifest: {
        name: 'Clinic Portal',
        short_name: 'Clinic',
        theme_color: '#123b63',
        background_color: '#f2f6f8',
        display: 'standalone',
        icons: [{ src: '/icon.svg', sizes: 'any', type: 'image/svg+xml', purpose: 'any' }],
      },
    }),
  ],
  server: { port: 5173, strictPort: true, proxy: { ...proxy, ...files } },
  preview: { proxy },
  test: { include: ['src/**/*.test.ts'] },
})
