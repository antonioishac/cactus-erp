// Carrinho e checkout: tudo roda no servidor. O token do carrinho (única credencial do comprador anônimo) fica
// em cookie httpOnly; o navegador nunca fala direto com a API.
import { cookies } from "next/headers";

const API = process.env.LOJA_API_URL ?? "http://localhost:8092";

export const COOKIE_CARRINHO = "carrinho";
export const COOKIE_PEDIDO = "pedido";
export const COOKIE_AVISO = "aviso";
export const COOKIE_RASCUNHO = "rascunho";
export const COOKIE_CONTA = "conta";

export interface ItemCarrinho {
  id: number;
  varianteProdutoLojaId: number;
  skuVariante: string;
  nomeProduto: string;
  quantidade: number;
  precoUnitario: number;
  valorTotal: number;
  opcoes?: { opcaoId: number; grupo: string; nome: string; preco: number }[];
  observacao?: string | null;
}

export interface Carrinho {
  token: string;
  situacao: string;
  valorTotal: number;
  itens: ItemCarrinho[];
  descontoCombos?: number;
  combos?: string[];
}

export interface OpcaoFrete {
  servico: string;
  nome: string;
  valor: number;
  prazoDias: number;
}

export interface Pagamento {
  formaPagamento: string;
  valor: number;
  situacao: string;
  codigoPagamento: string | null;
}

export interface Acompanhamento {
  pedidoId: number;
  situacao: string;
  valorTotal: number;
  servicoFrete: string | null;
  prazoFreteDias: number | null;
  transportadora: string | null;
  codigoRastreio: string | null;
  tempoEstimadoMin?: number | null;
  etapa?: string | null;
  formaPagamento?: string | null;
  trocoPara?: number | null;
  entregadorNome?: string | null;
  codigoEntrega?: string | null;
}

/** Erro da API com a mensagem legível do ProblemDetail. */
export class ErroApi extends Error {
  constructor(
    public status: number,
    message: string,
  ) {
    super(message);
  }
}

export async function chamar<T = void>(
  metodo: string,
  caminho: string,
  corpo?: unknown,
  cabecalhos: Record<string, string> = {},
): Promise<T> {
  const resposta = await fetch(`${API}/api/v1${caminho}`, {
    method: metodo,
    headers: corpo === undefined ? cabecalhos : { "Content-Type": "application/json", ...cabecalhos },
    body: corpo === undefined ? undefined : JSON.stringify(corpo),
    cache: "no-store",
  });
  const texto = await resposta.text();
  if (!resposta.ok) {
    let mensagem = "Não foi possível concluir. Tente de novo.";
    try {
      const problema = JSON.parse(texto);
      // 5xx não repassa detalhe interno para o comprador.
      if (resposta.status < 500 && typeof problema.detail === "string") mensagem = problema.detail;
    } catch {
      // corpo não é JSON
    }
    throw new ErroApi(resposta.status, mensagem);
  }
  return (texto ? JSON.parse(texto) : undefined) as T;
}

const opcoesCookie = {
  httpOnly: true,
  sameSite: "lax" as const,
  secure: process.env.NODE_ENV === "production" && process.env.LOJA_COOKIE_INSEGURO !== "1",
  path: "/",
};

export async function gravarCookie(nome: string, valor: string, segundos: number) {
  (await cookies()).set(nome, valor, { ...opcoesCookie, maxAge: segundos });
}

export async function lerCookie(nome: string): Promise<string | undefined> {
  const valor = (await cookies()).get(nome)?.value;
  return valor || undefined;
}

export async function apagarCookie(nome: string) {
  (await cookies()).delete(nome);
}

/** O que o comprador já tinha digitado no checkout, para não perder num erro. */
export async function rascunho(): Promise<Record<string, string>> {
  try {
    return JSON.parse((await lerCookie(COOKIE_RASCUNHO)) ?? "{}");
  } catch {
    return {};
  }
}

/** Carrinho aberto do visitante, ou null (sem cookie, inexistente, expirado ou já finalizado). */
export async function carrinhoAtual(): Promise<Carrinho | null> {
  const token = await lerCookie(COOKIE_CARRINHO);
  if (!token) return null;
  try {
    const carrinho = await chamar<Carrinho>("GET", `/carrinhos/${encodeURIComponent(token)}`);
    return carrinho.situacao === "ABERTO" ? carrinho : null;
  } catch (e) {
    if (e instanceof ErroApi && e.status === 404) return null;
    throw e;
  }
}
