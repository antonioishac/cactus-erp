/** @type {import('next').NextConfig} */
const dev = process.env.NODE_ENV !== "production";

// CSP funcional: o Next injeta scripts/estilos inline (bootstrap, tema, JSON-LD), então 'unsafe-inline' fica até migrar para nonce.
// next/font serve as fontes do próprio domínio; GA/GTM/Pixel (Rastreio.tsx) precisam dos hosts abaixo.
const csp = [
  "default-src 'self'",
  `script-src 'self' 'unsafe-inline'${dev ? " 'unsafe-eval'" : ""} https://www.googletagmanager.com https://connect.facebook.net`,
  "style-src 'self' 'unsafe-inline'",
  "img-src 'self' data: blob: https:",
  "font-src 'self' data:",
  `connect-src 'self'${dev ? " ws: wss:" : ""} https://www.google-analytics.com https://*.google-analytics.com https://*.analytics.google.com https://www.googletagmanager.com https://www.facebook.com https://connect.facebook.net`,
  "frame-src 'self' https://www.googletagmanager.com",
  "frame-ancestors 'none'",
  "base-uri 'self'",
  "form-action 'self'",
  "object-src 'none'",
].join("; ");

const nextConfig = {
  async headers() {
    return [
      {
        source: "/:path*",
        headers: [
          { key: "Content-Security-Policy", value: csp },
          { key: "X-Frame-Options", value: "DENY" },
          { key: "X-Content-Type-Options", value: "nosniff" },
          { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
          { key: "Permissions-Policy", value: "camera=(), microphone=(), geolocation=(), payment=(), usb=()" },
        ],
      },
    ];
  },
  // Permite um build de produção ao lado do `next dev` (que usa .next): NEXT_DIST_DIR=.next-prod
  distDir: process.env.NEXT_DIST_DIR || ".next",
  poweredByHeader: false,
  compress: true,
  images: {
    // As fotos vêm da API pelas rotas do próprio site; o otimizador reduz, converte para AVIF/WebP e guarda em cache.
    localPatterns: [{ pathname: "/imagens/**" }, { pathname: "/logo" }, { pathname: "/banner/**" }],
    formats: ["image/avif", "image/webp"],
    minimumCacheTTL: 86400,
  },
};

export default nextConfig;
