/// <reference types="vitest/config" />
import react from '@vitejs/plugin-react'
import { createHash } from 'node:crypto'
import { readdirSync, readFileSync, writeFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { defineConfig, type Plugin } from 'vite'

/** Preenche no dist/sw.js a lista de arquivos do app e a versão (hash do conteúdo). */
function cacheOffline(): Plugin {
  let dist = ''
  return {
    name: 'cactus-cache-offline',
    apply: 'build',
    configResolved(config) {
      dist = resolve(config.root, config.build.outDir)
    },
    closeBundle() {
      const assets = readdirSync(resolve(dist, 'assets'))
        .filter((f) => !f.endsWith('.map'))
        .map((f) => `/assets/${f}`)
      const fixos = readdirSync(dist)
        .filter((f) => /^(index\.html|site\.webmanifest|favicon.*|icon-.*|apple-touch-icon\.png|logo-.*\.svg)$/.test(f))
        .map((f) => `/${f}`)
      const arquivos = [...fixos, ...assets].sort()
      const sw = readFileSync(resolve(dist, 'sw.js'), 'utf-8')
      const hash = createHash('sha256').update(sw)
      for (const arquivo of arquivos) hash.update(arquivo).update(readFileSync(resolve(dist, `.${arquivo}`)))
      writeFileSync(
        resolve(dist, 'sw.js'),
        sw
          .replace("const VERSAO = 'dev'", `const VERSAO = '${hash.digest('hex').slice(0, 12)}'`)
          .replace('const ARQUIVOS = []', `const ARQUIVOS = ${JSON.stringify(arquivos)}`),
      )
    },
  }
}

// https://vite.dev/config/
export default defineConfig({
  plugins: [react(), cacheOffline()],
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
