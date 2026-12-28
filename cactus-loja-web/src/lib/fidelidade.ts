import { chamar } from "@/lib/carrinho";
import { subdominio } from "@/lib/loja-do-host";

export interface ProgramaFidelidade {
  pontosAtivo: boolean;
  resgateMinimo: number;
  selosAtivo: boolean;
  selosNecessarios: number;
  seloPremio: number;
  cashbackAtivo: boolean;
  cashbackPercentual: number;
  indicacaoAtivo: boolean;
  indicacaoBonusIndicador: number;
  indicacaoBonusIndicado: number;
}

export interface SaldoFidelidade {
  programa: ProgramaFidelidade;
  pontos: number;
  selos: number;
  credito: number;
  codigoIndicacao: string | null;
  extrato: { carteira: string; valor: number; descricao: string; criadoEm: string }[];
}

/** Sem o programa (ou com a API fora) a loja segue igual. */
export async function programaFidelidade() {
  return chamar<ProgramaFidelidade>("GET", `/vitrine/${await subdominio()}/fidelidade/programa`).catch(() => null);
}

export async function saldoFidelidade(sessao: string) {
  return chamar<SaldoFidelidade>("GET", `/vitrine/${await subdominio()}/fidelidade`, undefined, { "X-Sessao-Cliente": sessao })
    .catch(() => null);
}
