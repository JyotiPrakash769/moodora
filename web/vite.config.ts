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
`
  return {
    name: 'moodora-security-headers',
    apply: 'build',
    generateBundle() {
      this.emitFile({ type: 'asset', fileName: '_headers', source: headers })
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
    plugins: [react(), tailwindcss(), securityHeaders(apiBase)],
    server: {
      // In development the backend runs on :8080; production builds call VITE_API_BASE (see docs/deploy.md).
      proxy: { '/api': 'http://localhost:8080' },
    },
  }
})
