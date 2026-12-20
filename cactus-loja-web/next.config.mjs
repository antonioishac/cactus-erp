/** @type {import('next').NextConfig} */
const nextConfig = {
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
