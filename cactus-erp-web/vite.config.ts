/// <reference types="vitest/config" />
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  // Resolução nativa de path aliases a partir de tsconfig.app.json ("paths"),
  // sem depender do plugin vite-tsconfig-paths (Vite 8+ já suporta isso).
  resolve: {
    tsconfigPaths: true,
  },
  server: {
    port: 5173,
  },
  // Vendors grandes separados em chunks próprios (cache de longo prazo entre
  // deploys: o código da aplicação muda com frequência, o vendor não). Só
  // agrupamento de node_modules — o split por rota vem do React.lazy no AppRouter.
  build: {
    rolldownOptions: {
      output: {
        manualChunks(id) {
          const path = id.replace(/\\/g, "/")
          if (!path.includes("/node_modules/")) return undefined
          if (/\/node_modules\/(react|react-dom|react-router|react-router-dom|scheduler)\//.test(path)) return "vendor-react"
          if (path.includes("/node_modules/@ant-design/icons/")) return "vendor-antd-icons"
          if (/\/node_modules\/(antd|@ant-design)\//.test(path)) return "vendor-antd"
          return "vendor"
        },
      },
    },
  },
  test: {
    environment: 'jsdom',
    globals: true,
    setupFiles: ['./src/test/setup.ts'],
  },
})
