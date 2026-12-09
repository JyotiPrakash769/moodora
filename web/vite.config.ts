import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig, loadEnv, type Plugin } from 'vite'

/**
 * Writes Cloudflare Pages' `_headers` file at build time, so the content security policy can name the API's
 * origin from VITE_API_BASE. Scripts, styles and fonts come only from the site itself; posters may come from
 * any https host a provider's terms allow.
 */
function securityHeaders(apiBase: string): Plugin {
  const api = apiBase ? new URL(apiBase).origin : ''
  const csp = [
    "default-src 'self'",
    "script-src 'self'",
    // Motion and the poster placeholders set inline style attributes.
    "style-src 'self' 'unsafe-inline'",
    "img-src 'self' data: https:",
    // Vite inlines the smallest font subsets as data: URLs.
    "font-src 'self' data:",
    `connect-src 'self'${api ? ' ' + api : ''}`,
    "media-src 'self' blob:",
    "object-src 'none'",
    "base-uri 'self'",
    "form-action 'self'",
    "frame-ancestors 'none'",
  ].join('; ')
  const headers = `/*
  Content-Security-Policy: ${csp}
  Strict-Transport-Security: max-age=31536000
  X-Content-Type-Options: nosniff
  Referrer-Policy: strict-origin-when-cross-origin
  Permissions-Policy: camera=(), geolocation=(), microphone=(self)

/assets/*
  Cache-Control: public, max-age=31536000, immutable

/app-config.json
  Cache-Control: no-cache
`
  return {
    name: 'moodora-security-headers',
    apply: 'build',
    generateBundle() {
      this.emitFile({ type: 'asset', fileName: '_headers', source: headers })
    },
  }
}

/**
 * Writes `app-config.json`, where the Android app looks up the API's current address at startup. With it, changing
 * VITE_API_BASE in Pages (for example after a quick tunnel gets a new address) moves the website and every
 * installed app at once, with no new APK.
 */
function appConfig(apiBase: string): Plugin {
  return {
    name: 'moodora-app-config',
    apply: 'build',
    generateBundle() {
      if (!apiBase) return
      const source = JSON.stringify({ apiBase: apiBase.replace(/\/*$/, '/') }) + '\n'
      this.emitFile({ type: 'asset', fileName: 'app-config.json', source })
    },
  }
}

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), 'VITE_')
  const apiBase = env.VITE_API_BASE ?? ''
  if (mode === 'production' && apiBase && !apiBase.startsWith('https://')) {
    throw new Error(`VITE_API_BASE must be an https:// address in production builds, got ${apiBase}`)
  }
  return {
    plugins: [react(), tailwindcss(), securityHeaders(apiBase), appConfig(apiBase)],
    server: {
      // In development the backend runs on :8080; production builds call VITE_API_BASE (see docs/deploy.md).
      // MOODORA_API_PROXY points the dev server at another backend, e.g. a second one on :8090.
      proxy: { '/api': process.env.MOODORA_API_PROXY ?? 'http://localhost:8080' },
    },
  }
})
