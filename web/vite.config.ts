import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    // In development the backend runs on :8080; production uses VITE_API_BASE.
    proxy: { '/api': 'http://localhost:8080' },
  },
})
