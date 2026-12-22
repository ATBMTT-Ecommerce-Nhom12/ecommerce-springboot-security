import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import path from 'path';

// [BEFORE - CODE CŨ]: Chưa cấu hình SECURITY_HEADERS -> Frontend 5173 thiếu cả 5/5 header bảo mật
// [AFTER - ĐÃ FIX]: Bổ sung đầy đủ CSP, nosniff, DENY, Referrer-Policy, Permissions-Policy cho dev & preview
const SECURITY_HEADERS = {
  'Content-Security-Policy':
    "default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; font-src 'self' https://fonts.gstatic.com; img-src 'self' data: blob: https://res.cloudinary.com https:; connect-src 'self' http://localhost:8081 http://localhost:5173 ws://localhost:5173; frame-src https://www.google.com; frame-ancestors 'none'; object-src 'none'; base-uri 'self'; form-action 'self'",
  'X-Content-Type-Options': 'nosniff',
  'X-Frame-Options': 'DENY',
  'Referrer-Policy': 'strict-origin-when-cross-origin',
  'Permissions-Policy': 'geolocation=(), microphone=(), camera=(), payment=(), usb=()',
  'X-XSS-Protection': '0',
};

export default defineConfig({
  resolve: {
    alias: {
      '@': path.resolve(__dirname, './src'),
    },
  },
  plugins: [react()],
  server: {
    headers: SECURITY_HEADERS,
    proxy: {
      '/thietbi247/api': {
        target: 'http://localhost:8081',
        changeOrigin: true,
        rewrite: (p) => p.replace(/^\/thietbi247\/api/, '/thietbi247/api'),
      },
    },
  },
  preview: {
    headers: SECURITY_HEADERS,
  },
});
