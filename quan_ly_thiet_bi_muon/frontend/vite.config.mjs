import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';
import { fileURLToPath } from 'node:url';

export default defineConfig(({ mode }) => {
  const { VITE_API_BASE_URL } = loadEnv(mode, process.cwd(), 'VITE_');
  const localBackend = 'http://localhost:8081';
  const apiOrigin = new URL(VITE_API_BASE_URL || localBackend, localBackend).origin;

  const contentSecurityPolicy = (dev) => [
    "default-src 'self'",
    "base-uri 'self'",
    "object-src 'none'",
    "form-action 'self'",
    `script-src 'self'${dev ? " 'unsafe-inline'" : ''}`,
    `style-src 'self' https://fonts.googleapis.com${dev ? " 'unsafe-inline'" : ''}`,
    "font-src 'self' https://fonts.gstatic.com",
    `img-src 'self' blob: data: https: ${apiOrigin}`,
    `connect-src 'self' ${apiOrigin} https://api.cloudinary.com${dev ? ' ws://localhost:5173' : ''}`,
    'frame-src https://www.google.com',
  ].join('; ');

  const headers = (dev) => ({
    'Content-Security-Policy': `${contentSecurityPolicy(dev)}; frame-ancestors 'none'`,
    'X-Content-Type-Options': 'nosniff',
    'X-Frame-Options': 'DENY',
    'Referrer-Policy': 'strict-origin-when-cross-origin',
  });

  return {
    resolve: { alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) } },
    plugins: [
      react(),
      {
        name: 'production-csp',
        apply: 'build',
        transformIndexHtml: {
          order: 'post',
          handler: () => [{
            tag: 'meta',
            attrs: {
              'http-equiv': 'Content-Security-Policy',
              content: contentSecurityPolicy(false),
            },
            injectTo: 'head-prepend',
          }],
        },
      },
    ],
    server: {
      host: 'localhost',
      port: 5173,
      strictPort: true,
      headers: headers(true),
      proxy: {
        '/thietbi247/api': {
          target: apiOrigin,
          changeOrigin: true,
        },
      },
    },
    preview: { headers: headers(false) },
  };
});
