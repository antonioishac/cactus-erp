// Cliente da API pública da vitrine (loja-virtual-service). Roda só no servidor (Server Components).

import { subdominio } from "@/lib/loja-do-host";

const API = process.env.LOJA_API_URL ?? "http://localhost:8092";

export interface Loja {
  id: number;
  nome: string;
  subdominio: string;
  emailContato: string | null;
  telefone: string | null;
  corPrimaria: string | null;
  /** muda a cada troca de logo; null sem logo */
  logo: string | null;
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
  const resposta = await fetch(`${API}/api/v1/vitrine/${await subdominio()}${caminho}`, { next: { revalidate: 30 } });
  if (!resposta.ok) {
    throw new ApiError(resposta.status, `Vitrine respondeu ${resposta.status} em ${caminho}`);
  }
  return (await resposta.json()) as T;
}

export interface Facetas {
  precoMinimo: number | null;
  precoMaximo: number | null;
  atributos: { nome: string; valores: { valor: string; total: number }[] }[];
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
}

export interface Promocao {
  tipo: "PERCENTUAL" | "VALOR_FIXO";
  valor: number;
  valorMinimo?: number;
  validoAte?: string;
  /** Produto ou categoria a que a promoção se restringe; vazio = pedido todo. */
  escopoNome?: string;
}

export const vitrine = {
  loja: () => get<Loja>(""),
  categorias: () => get<Categoria[]>("/categorias"),
  promocoes: () => get<Promocao[]>("/promocoes"),
  produtos: (opcoes: OpcoesProdutos = {}) => {
    const params = new URLSearchParams({ size: String(opcoes.tamanho ?? 12), page: String(opcoes.pagina ?? 0) });
    if (opcoes.categoriaId) params.set("categoriaId", String(opcoes.categoriaId));
    if (opcoes.busca) params.set("busca", opcoes.busca);
    if (opcoes.precoMinimo) params.set("precoMinimo", opcoes.precoMinimo);
    if (opcoes.precoMaximo) params.set("precoMaximo", opcoes.precoMaximo);
    if (opcoes.disponiveis) params.set("disponiveis", "true");
    for (const a of opcoes.atributos ?? []) params.append("atributo", a);
    if (opcoes.ordem) params.set("ordem", opcoes.ordem);
    return get<Pagina<Produto>>(`/produtos?${params}`);
  },
  facetas: (opcoes: { categoriaId?: number; busca?: string } = {}) => {
    const params = new URLSearchParams();
    if (opcoes.categoriaId) params.set("categoriaId", String(opcoes.categoriaId));
    if (opcoes.busca) params.set("busca", opcoes.busca);
    return get<Facetas>(`/facetas?${params}`);
  },
  produto: (id: number) => get<Produto>(`/produtos/${id}`),
  avaliacoes: (id: number) => get<Pagina<Avaliacao>>(`/produtos/${id}/avaliacoes?size=10`),
};

export const moeda = (valor: number) => valor.toLocaleString("pt-BR", { style: "currency", currency: "BRL" });
