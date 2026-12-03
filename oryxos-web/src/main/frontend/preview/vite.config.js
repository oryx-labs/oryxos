import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// A separate readonly build preserves the existing full administration app.
export default defineConfig(({ mode }) => {
  const spring = mode === 'spring'
  const proxy = { '/api': { target: process.env.ORYXOS_API_TARGET || 'http://127.0.0.1:8080', changeOrigin: true } }
  return {
    base: spring ? '/admin-readonly/' : '/admin/',
    plugins: [vue()],
    server: { proxy },
    preview: { proxy },
    build: { outDir: spring ? '../../resources/static/admin-readonly' : 'dist', emptyOutDir: true },
  }
})
