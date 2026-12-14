// Gera tipos TypeScript a partir do OpenAPI (springdoc) dos serviços em execução.
// Uso: npm run gen:api            -> todos os serviços acessíveis
//      npm run gen:api financeiro -> só um
// openapi-typescript roda via npx (não é dependência do projeto: o peer dele pede TypeScript 5.x).
import { execFileSync } from 'node:child_process'

const SERVICOS = {
  'cadastro-base': 8081, seguranca: 8082, estoque: 8083, compras: 8084, documentos: 8085,
  bi: 8086, sincronizacao: 8087, vendas: 8088, fiscal: 8089, os: 8090, crm: 8091,
  'loja-virtual': 8092, financeiro: 8093, contabilidade: 8094,
}
const alvo = process.argv[2]
const lista = alvo ? { [alvo]: SERVICOS[alvo] } : SERVICOS
if (alvo && !SERVICOS[alvo]) { console.error(`Serviço desconhecido: ${alvo}`); process.exit(1) }

for (const [nome, porta] of Object.entries(lista)) {
  const url = `http://localhost:${porta}/v3/api-docs`
  try {
    const r = await fetch(url, { signal: AbortSignal.timeout(15000) })
    if (!r.ok) throw new Error(String(r.status))
  } catch {
    console.warn(`- ${nome}: fora do ar (${url}), ignorado`)
    continue
  }
  execFileSync('npx', ['--yes', 'openapi-typescript@7', url, '-o', `src/shared/api/generated/${nome}.d.ts`],
    { stdio: 'inherit', shell: true })
}
