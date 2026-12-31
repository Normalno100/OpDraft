import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

const BACKEND_TARGET = 'http://localhost:8080';
const API_PREFIXES = [
  '/network',
  '/substations',
  '/bays',
  '/devices',
  '/tasks',
  '/blanks',
  '/notifications',
  '/archive',
  '/config',
];

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    strictPort: true,
    proxy: Object.fromEntries(
      API_PREFIXES.map((prefix) => [prefix, { target: BACKEND_TARGET, changeOrigin: true }]),
    ),
  },
  build: {
    rollupOptions: {
      input: {
        main: 'index.html',
        'silent-renew': 'silent-renew.html',
      },
    },
  },
});
