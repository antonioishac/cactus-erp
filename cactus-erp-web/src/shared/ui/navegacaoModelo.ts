/**
 * Regras puras da navegação (sem React): seções do menu, subgrupos dos módulos grandes, busca de telas e trilha.
 * Separado do `NavConfig.tsx` (que carrega ícones) para testar sem renderizar nada.
 */

export interface NavFilho {
  key: string
  label: string
  path: string
  requiredAuthorities: string[]
}

export interface NavModulo {
  key: string
  label: string
  path: string
  requiredAuthorities: string[]
  children?: NavFilho[]
}

/** Seções do menu lateral, na ordem em que aparecem. Módulo fora de qualquer seção cai em "Outros". */
export const SECOES: { titulo: string; modulos: string[] }[] = [
  { titulo: 'Cadastros', modulos: ['cadastro-base'] },
  { titulo: 'Suprimentos', modulos: ['estoque', 'compras'] },
  { titulo: 'Comercial', modulos: ['vendas', 'crm', 'os', 'loja-virtual'] },
  { titulo: 'Financeiro e fiscal', modulos: ['financeiro', 'contabilidade', 'fiscal'] },
  { titulo: 'Inteligência e documentos', modulos: ['bi', 'ged'] },
  { titulo: 'Plataforma', modulos: ['sincronizacao', 'seguranca'] },
]

/** Quebra os módulos de muitos itens em grupos com título (chave do filho → grupo). Filho fora de grupo fica no topo. */
export const SUBGRUPOS: Record<string, { titulo: string; filhos: string[] }[]> = {
  estoque: [
    { titulo: 'Operação', filhos: ['estoque-depositos', 'estoque-saldos', 'estoque-movimentos', 'estoque-transferencias', 'estoque-inventarios', 'estoque-consignacoes', 'estoque-qualidade'] },
    { titulo: 'Rastreio e composição', filhos: ['estoque-lotes', 'estoque-numeros-serie', 'estoque-kits'] },
    { titulo: 'Análise', filhos: ['estoque-ficha-movimentacao', 'estoque-reposicao', 'estoque-pontos-reposicao', 'estoque-curva-abc', 'estoque-relatorios'] },
    { titulo: 'Ajustes', filhos: ['estoque-configuracao'] },
  ],
  financeiro: [
    { titulo: 'Contas', filhos: ['financeiro-contas-receber', 'financeiro-contas-pagar', 'financeiro-titulos-em-aberto', 'financeiro-cobranca'] },
    { titulo: 'Caixa e bancos', filhos: ['financeiro-contas-bancarias', 'financeiro-movimentos', 'financeiro-transferencias', 'financeiro-aplicacoes', 'financeiro-cheques-emitidos', 'financeiro-cheques-recebidos'] },
    { titulo: 'Conciliação e cartões', filhos: ['financeiro-conciliacao', 'financeiro-edi', 'financeiro-recebiveis-cartao', 'financeiro-taxas-adquirencia'] },
    { titulo: 'Posição', filhos: ['financeiro-posicao-caixa', 'financeiro-fluxo-caixa'] },
    { titulo: 'Cadastros do módulo', filhos: ['financeiro-naturezas', 'financeiro-tipos-documento', 'financeiro-configuracao'] },
  ],
  'cadastro-base': [
    { titulo: 'Pessoas', filhos: ['cadastro-base-clientes', 'cadastro-base-fornecedores', 'cadastro-base-transportadoras', 'cadastro-base-colaboradores', 'cadastro-base-empresas'] },
    { titulo: 'Produtos', filhos: ['cadastro-base-produtos', 'cadastro-base-tabelas-preco'] },
    { titulo: 'Tributação', filhos: ['cadastro-base-grupos-tributarios', 'cadastro-base-operacoes-fiscais', 'cadastro-base-configuracoes-tributarias'] },
  ],
  vendas: [
    { titulo: 'Movimento', filhos: ['vendas-orcamentos', 'vendas-vendas', 'vendas-pdv'] },
    { titulo: 'Comissionamento', filhos: ['vendas-vendedores', 'vendas-comissao-perfis', 'vendas-comissoes'] },
    { titulo: 'Parâmetros', filhos: ['vendas-condicoes-pagamento', 'vendas-notas-fiscais-tipos'] },
  ],
  'loja-virtual': [
    { titulo: 'Catálogo', filhos: ['loja-virtual-lojas', 'loja-virtual-categorias', 'loja-virtual-atributos', 'loja-virtual-produtos'] },
    { titulo: 'Vendas online', filhos: ['loja-virtual-pedidos', 'loja-virtual-devolucoes', 'loja-virtual-cupons', 'loja-virtual-avaliacoes'] },
    { titulo: 'Gestão', filhos: ['loja-virtual-desempenho', 'loja-virtual-mensalidades'] },
  ],
}

/** Ignora acento e caixa: "conciliacao" acha "Conciliação". */
export function normalizar(texto: string): string {
  return texto.normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase().trim()
}

export interface TelaBuscavel {
  path: string
  titulo: string
  modulo: string
}

/** Todas as telas navegáveis (módulo sem filhos conta como tela; com filhos, só os filhos). */
export function telasDe(modulos: NavModulo[]): TelaBuscavel[] {
  return modulos.flatMap((m) =>
    m.children && m.children.length > 0
      ? m.children.map((c) => ({ path: c.path, titulo: c.label, modulo: m.label }))
      : [{ path: m.path, titulo: m.label, modulo: m.label }],
  )
}

/**
 * Busca por todas as palavras digitadas (qualquer ordem), no título ou no módulo. Título que começa com o termo
 * vem antes; depois título que contém; depois só o módulo.
 */
export function buscarTelas(telas: TelaBuscavel[], termo: string, limite = 12): TelaBuscavel[] {
  const palavras = normalizar(termo).split(/\s+/).filter(Boolean)
  if (palavras.length === 0) return []
  const pontuadas = telas.flatMap((t) => {
    const titulo = normalizar(t.titulo)
    const completo = `${titulo} ${normalizar(t.modulo)}`
    if (!palavras.every((p) => completo.includes(p))) return []
    const nota = titulo.startsWith(palavras[0] ?? '') ? 0 : palavras.every((p) => titulo.includes(p)) ? 1 : 2
    return [{ t, nota }]
  })
  return pontuadas.sort((a, b) => a.nota - b.nota || a.t.titulo.localeCompare(b.t.titulo, 'pt-BR')).slice(0, limite).map((p) => p.t)
}

/** Trilha "Módulo › Tela" da URL atual, pelo caminho mais específico que bate; vazia na raiz ou fora do menu. */
export function trilha(modulos: NavModulo[], pathname: string): string[] {
  const alvo = telasDe(modulos)
    .filter((t) => pathname === t.path || pathname.startsWith(`${t.path}/`))
    .sort((a, b) => b.path.length - a.path.length)[0]
  if (!alvo) return []
  return alvo.modulo === alvo.titulo ? [alvo.titulo] : [alvo.modulo, alvo.titulo]
}

/** Módulos visíveis agrupados nas seções, na ordem de {@link SECOES}; os que sobrarem vão para "Outros". */
export function agruparSecoes<T extends { key: string }>(modulos: T[]): { titulo: string; modulos: T[] }[] {
  const usados = new Set<string>()
  const secoes = SECOES.map((s) => {
    const itens = s.modulos.flatMap((k) => modulos.filter((m) => m.key === k))
    itens.forEach((m) => usados.add(m.key))
    return { titulo: s.titulo, modulos: itens }
  }).filter((s) => s.modulos.length > 0)
  const resto = modulos.filter((m) => !usados.has(m.key))
  return resto.length > 0 ? [...secoes, { titulo: 'Outros', modulos: resto }] : secoes
}

/** Filhos de um módulo repartidos nos subgrupos; os que não constam em nenhum ficam soltos no topo. */
export function repartirFilhos<T extends { key: string }>(moduloKey: string, filhos: T[]): { titulo?: string; filhos: T[] }[] {
  const grupos = SUBGRUPOS[moduloKey]
  if (!grupos) return [{ filhos }]
  const usados = new Set<string>()
  const montados = grupos
    .map((g) => {
      const itens = g.filhos.flatMap((k) => filhos.filter((f) => f.key === k))
      itens.forEach((f) => usados.add(f.key))
      return { titulo: g.titulo, filhos: itens }
    })
    .filter((g) => g.filhos.length > 0)
  const soltos = filhos.filter((f) => !usados.has(f.key))
  return soltos.length > 0 ? [{ filhos: soltos }, ...montados] : montados
}
