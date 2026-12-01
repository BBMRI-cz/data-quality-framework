import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import path from 'node:path'

const PROXY_TARGET = "http://localhost:8081"

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': path.resolve(__dirname, './src'),
    },
  },
  server: {
    port: 5173,
    proxy: {
      '^/api': {
        target: PROXY_TARGET,
        changeOrigin: true,
      },
    },
  },
  base: './', // Relative asset URLs, resolved against the <base href> injected at runtime
  build: {
    outDir: 'dist', // Default output directory, matches Dockerfile
    assetsDir: 'assets', // Default, ensures assets are organized
  },
})