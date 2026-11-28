import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

const proxy = { '/api': process.env.KADAI_API_PROXY || 'http://127.0.0.1:8000' };

export default defineConfig({
  plugins: [react()],
  server: { proxy },
  preview: { proxy },
  build: {
    chunkSizeWarningLimit: 1200,
    rollupOptions: { output: {
      manualChunks: { charts: ['recharts'], react: ['react', 'react-dom', 'react-router-dom'] },
    }, input: { app: 'index.html', docs: 'api-docs.html' } },
  },
});
