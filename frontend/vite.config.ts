import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import { createHash } from 'node:crypto';
import { readdirSync, readFileSync, writeFileSync } from 'node:fs';
import { resolve } from 'node:path';

const proxy = { '/api': process.env.KADAI_API_PROXY || 'http://127.0.0.1:8000' };

export default defineConfig({
  plugins: [react(), {
    name: 'kadai-shell-cache-version',
    apply: 'build',
    closeBundle() {
      const worker = resolve('dist/sw.js');
      const shell = readFileSync(resolve('dist/index.html'));
      const appChunks = readdirSync(resolve('dist/assets'))
        .filter(name => name.endsWith('.js') && !name.startsWith('docs-'))
        .map(name => '/assets/'+name);
      const manifest = JSON.stringify(appChunks);
      const hash = createHash('sha256').update(shell).update(manifest).digest('hex').slice(0, 12);
      const serviceWorker = readFileSync(worker, 'utf8')
        .replace('kadai-shell-v1', 'kadai-shell-'+hash)
        .replace('[] /* app chunks */', manifest);
      writeFileSync(worker, serviceWorker);
    },
  }],
  server: { proxy },
  preview: { proxy },
  build: {
    chunkSizeWarningLimit: 1200,
    rollupOptions: { output: {
      manualChunks: { charts: ['recharts'], react: ['react', 'react-dom', 'react-router-dom'] },
    }, input: { app: 'index.html', docs: 'api-docs.html' } },
  },
});
