// Cliente da API pública da vitrine (loja-virtual-service). Roda só no servidor (Server Components).

import { subdominio } from "@/lib/loja-do-host";

const API = process.env.LOJA_API_URL ?? "http://localhost:8092";

export interface Loja {
  pagamentoNaEntrega?: boolean;
  id: number;
  nome: string;
  subdominio: string;
  emailContato: string | null;
  telefone: string | null;
  corPrimaria: string | null;
  /** muda a cada troca de logo; null sem logo */
  logo: string | null;
  /** parcelas no cartão sem juros, da configuração de pagamento da loja */
  parcelasSemJuros: number;
  parcelasMax: number;
  /** valor mínimo de cada parcela no cartão */
  parcelaMinima: number;
  /** false = fora do horário ou fechada na hora: o carrinho funciona, mas não finaliza */
  aberta?: boolean;
  proximaAbertura?: string | null;
  entrega?: Entrega | null;
}

export interface Entrega {
  pedidoMinimo: number | null;
  tempoEntregaMin: number | null;
  tempoRetiradaMin: number | null;
  somenteBairro: boolean;
  bairros: { bairro: string; taxa: number; tempoMinutos: number | null }[];
}

export interface GrupoOpcao {
  id: number;
  nome: string;
  minEscolhas: number;
  maxEscolhas: number;
  regraPreco: "SOMA" | "MAIOR";
  opcoes: { id: number; nome: string; preco: number; ativa: boolean }[];
}

export interface Categoria {
  id: number;
  categoriaPaiId: number | null;
  nome: string;
  ordem: number;
}

export interface Atributo {
  atributoCategoriaId: number;
  atributoCategoriaNome: string;
  valor: string;
}

export interface Variante {
  id: number;
  sku: string;
  precoVenda: number;
  precoPromocional: number | null;
  pesoKg: number | null;
  disponivel: boolean;
  atributos: Atributo[];
}

export interface Avaliacao {
  autor: string;
  nota: number;
  comentario: string | null;
  resposta: string | null;
  data: string;
}

export interface Produto {
  notaMedia: number | null;
  totalAvaliacoes: number;
  id: number;
  categoriaId: number;
  categoriaNome: string;
  nome: string;
  descricao: string | null;
  marca: string | null;
  precoAPartirDe: number | null;
  disponivel: boolean;
  variantes: Variante[];
  /** ids das imagens, a principal primeiro */
  imagens: number[];
  // Vitrine v2
  precoDe?: number | null;
  descontoPercentual?: number;
  emPromocao?: boolean;
  novo?: boolean;
  freteGratis?: boolean;
  vendidos?: number;
  imagemPrincipalId?: number | null;
  cores?: string[];
}

export interface Pagina<T> {
  conteudo: T[];
  paginaAtual: number;
  tamanhoPagina: number;
  totalRegistros: number;
  totalPaginas: number;
  primeiraPagina: boolean;
  ultimaPagina: boolean;
}

/** Erro com o status HTTP da API (404 = loja/produto inexistente ou inativo). */
export class ApiError extends Error {
  constructor(
    public status: number,
    message: string,
  ) {
    super(message);
  }
}

async function get<T>(caminho: string): Promise<T> {
  const resposta = await fetch(`${API}/api/v1/vitrine/${await subdominio()}${caminho}`, { next: { revalidate: 30 }, signal: AbortSignal.timeout(15000) });
  if (!resposta.ok) {
    throw new ApiError(resposta.status, `Vitrine respondeu ${resposta.status} em ${caminho}`);
  }
  return (await resposta.json()) as T;
}

export interface Facetas {
  precoMinimo: number | null;
  precoMaximo: number | null;
  atributos: { nome: string; valores: { valor: string; total: number }[] }[];
  // Vitrine v2
  totalProdutos?: number;
  marcas?: { valor: string; total: number }[];
  categorias?: { id: number; nome: string; total: number }[];
  notas?: { estrelasOuMais: number; total: number }[];
  emPromocao?: number;
  freteGratis?: number;
  disponiveis?: number;
}

export interface Sugestoes {
  termo: string;
  produtos: { id: number; nome: string; marca: string | null; categoriaNome: string; preco: number | null; imagemId: number | null }[];
  categorias: { id: number; nome: string }[];
  marcas: (string | { valor?: string; nome?: string })[];
}

export interface ResumoAvaliacoes {
  notaMedia: number | null;
  total: number;
  distribuicao: Record<string, number>;
}

export interface OpcaoCotacao {
  servico: string;
  nome: string;
  valor: number;
  valorOriginal: number;
  prazoDias: number;
  gratis: boolean;
  /** true só quando o cupom FRETE_GRATIS foi o motivo do frete grátis (ausente em respostas antigas). */
  gratisPorCupom?: boolean;
}

export interface Cotacao {
  subtotal: number;
  freteGratisAcima: number | null;
  faltaParaFreteGratis: number | null;
  opcoes: OpcaoCotacao[];
}

export interface OpcoesProdutos {
  categoriaId?: number;
  busca?: string;
  pagina?: number;
  tamanho?: number;
  precoMinimo?: string;
  precoMaximo?: string;
  disponiveis?: boolean;
  /** pares "Nome:Valor" */
  atributos?: string[];
  ordem?: string;
  marca?: string[];
  notaMinima?: number;
  freteGratis?: boolean;
  emPromocao?: boolean;
}

export interface Promocao {
  tipo: "PERCENTUAL" | "VALOR_FIXO";
  valor: number;
  valorMinimo?: number;
  validoAte?: string;
  /** Produto ou categoria a que a promoção se restringe; vazio = pedido todo. */
  escopoNome?: string;
}

export interface Oferta {
  id: number;
  tipo: "HORARIO" | "COMBO";
  nome: string;
  ativaAgora: boolean;
  /** 1 = segunda ... 7 = domingo; vazio = todos os dias. */
  diasSemana: number[];
  horaInicio?: string | null;
  horaFim?: string | null;
  descontoPercentual?: number | null;
  escopoNome?: string | null;
  precoCombo?: number | null;
  precoNormal?: number | null;
  itens: { varianteId: number; produtoId: number; nome: string; sku: string; quantidade: number; exigeOpcao?: boolean }[];
}

export interface Banner {
  id: number;
  titulo: string;
  subtitulo: string | null;
  textoBotao: string | null;
  link: string | null;
  posicao: "HERO" | "FAIXA";
  temImagem: boolean;
  versaoImagem: string | null;
}

export interface Personalizacao {
  corPrimaria: string | null;
  corSecundaria: string | null;
  corDestaque: string | null;
  slogan: string | null;
  textoAnuncio: string | null;
  sobre: string | null;
  whatsapp: string | null;
  instagram: string | null;
  facebook: string | null;
  textoRodape: string | null;
}

export const vitrine = {
  /** Contrato bruto do white label (normalizado em tema-loja.ts). */
  tema: () => get<unknown>("/tema"),
  pagina: (slug: string) => get<{ slug: string; titulo: string; conteudo: string; descricao?: string | null }>(`/paginas/${encodeURIComponent(slug)}`),
  banners: () => get<Banner[]>("/banners"),
  personalizacao: () => get<Personalizacao>("/personalizacao"),
  loja: () => get<Loja>(""),
  categorias: () => get<Categoria[]>("/categorias"),
  promocoes: () => get<Promocao[]>("/promocoes"),
  ofertas: () => get<Oferta[]>("/ofertas"),
  produtos: (opcoes: OpcoesProdutos = {}) => {
    const params = new URLSearchParams({ size: String(opcoes.tamanho ?? 12), page: String(opcoes.pagina ?? 0) });
    if (opcoes.categoriaId) params.set("categoriaId", String(opcoes.categoriaId));
    if (opcoes.busca) params.set("busca", opcoes.busca);
    if (opcoes.precoMinimo) params.set("precoMinimo", opcoes.precoMinimo);
    if (opcoes.precoMaximo) params.set("precoMaximo", opcoes.precoMaximo);
    if (opcoes.disponiveis) params.set("disponiveis", "true");
    for (const a of opcoes.atributos ?? []) params.append("atributo", a);
    if (opcoes.ordem) params.set("ordem", opcoes.ordem);
    for (const m of opcoes.marca ?? []) params.append("marca", m);
    if (opcoes.notaMinima) params.set("notaMinima", String(opcoes.notaMinima));
    if (opcoes.freteGratis) params.set("freteGratis", "true");
    if (opcoes.emPromocao) params.set("emPromocao", "true");
    return get<Pagina<Produto>>(`/produtos?${params}`);
  },
  facetas: (opcoes: { categoriaId?: number; busca?: string } = {}) => {
    const params = new URLSearchParams();
    if (opcoes.categoriaId) params.set("categoriaId", String(opcoes.categoriaId));
    if (opcoes.busca) params.set("busca", opcoes.busca);
    return get<Facetas>(`/facetas?${params}`);
  },
  produto: (id: number) => get<Produto>(`/produtos/${id}`),
  opcoes: (id: number) => get<GrupoOpcao[]>(`/produtos/${id}/opcoes`),
  avaliacoes: (id: number, o: { tamanho?: number; nota?: number; ordem?: string; pagina?: number } = {}) => {
    const p = new URLSearchParams({ size: String(o.tamanho ?? 10), page: String(o.pagina ?? 0) });
    if (o.nota) p.set("nota", String(o.nota));
    if (o.ordem) p.set("ordem", o.ordem);
    return get<Pagina<Avaliacao>>(`/produtos/${id}/avaliacoes?${p}`);
  },
  resumoAvaliacoes: (id: number) => get<ResumoAvaliacoes>(`/produtos/${id}/avaliacoes/resumo`),
  relacionados: (id: number) => get<Produto[]>(`/produtos/${id}/relacionados`),
  levaTambem: (varianteIds: number[]) => get<Produto[]>(`/leve-tambem?varianteIds=${varianteIds.join(",")}`),
  quemComprouTambem: (id: number) => get<Produto[]>(`/produtos/${id}/quem-comprou-tambem`),
  sugestoes: (q: string) => get<Sugestoes>(`/busca/sugestoes?q=${encodeURIComponent(q)}`),
};

export { moeda } from "@/lib/produto-util";
