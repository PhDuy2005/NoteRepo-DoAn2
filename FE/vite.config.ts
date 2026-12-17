import { fileURLToPath, URL } from 'node:url';
import { defineConfig } from 'vite';
import vue from '@vitejs/plugin-vue';

const apiProxyTarget = process.env.W6_API_PROXY_TARGET || 'http://localhost:8080';

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: apiProxyTarget,
        // Preserve the browser host so the backend sees the proxied request as same-origin.
        changeOrigin: false,
      },
      '/actuator': {
        target: apiProxyTarget,
        // Preserve the browser host so the backend sees the proxied request as same-origin.
        changeOrigin: false,
      },
    },
  },
});
