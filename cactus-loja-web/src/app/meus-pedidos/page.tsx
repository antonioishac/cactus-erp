import Link from "next/link";
import { redirect } from "next/navigation";
import { pedirDevolucao, sair } from "@/lib/acoes";
import { moeda } from "@/lib/api";
import { COOKIE_CONTA, ErroApi, chamar, lerCookie } from "@/lib/carrinho";
import { subdominio } from "@/lib/loja-do-host";
import { SITUACAO } from "@/lib/situacao";

interface MeuPedido {
  id: number;
  dataCriacao: string;
  situacao: string;
  valorTotal: number;
  transportadora: string | null;
  codigoRastreio: string | null;
  itens: { nome: string; quantidade: number; valorTotal: number }[];
  podeDevolver: boolean;
  devolucao: string | null;
  devolucaoResposta: string | null;
}

const DEVOLUCAO: Record<string, string> = {
  SOLICITADA: "Devolução em análise",
  APROVADA: "Devolução aprovada: envie os produtos de volta",
  RECUSADA: "Devolução não aprovada",
  CONCLUIDA: "Devolução concluída",
};

interface Props {
  searchParams: Promise<{ pagina?: string }>;
}

export const metadata = { title: "Meus pedidos", robots: { index: false } };

export default async function MeusPedidosPage({ searchParams }: Props) {
  const sessao = await lerCookie(COOKIE_CONTA);
  if (!sessao) redirect("/entrar");
  const pagina = Math.max(0, Math.trunc(Number((await searchParams).pagina) || 0));

  let resultado: { conteudo: MeuPedido[]; primeiraPagina: boolean; ultimaPagina: boolean };
  try {
    resultado = await chamar("GET", `/vitrine/${await subdominio()}/meus-pedidos?page=${pagina}`, undefined, {
      "X-Sessao-Cliente": sessao,
    });
  } catch (e) {
    if (e instanceof ErroApi && e.status === 422) redirect("/entrar");
    throw e;
  }

  return (
    <div className="detalhe">
      <div className="linha">
        <h1>Meus pedidos</h1>
        <form action={sair}>
          <button type="submit" className="discreto">Sair</button>
        </form>
      </div>
      {resultado.conteudo.length === 0 && <p className="vazio">Nenhum pedido.</p>}
      <div className="variantes">
        {resultado.conteudo.map((p) => (
          <div key={p.id} className="variante">
            <span>
              <strong>Pedido #{p.id}</strong>{" "}
              <span className="suave">{new Date(p.dataCriacao).toLocaleDateString("pt-BR", { timeZone: "America/Sao_Paulo" })}</span>
              <br />
              {p.itens.map((i) => `${Number(i.quantidade)}× ${i.nome}`).join(", ")}
              {p.codigoRastreio && (
                <>
                  <br />
                  <span className="suave">Rastreio{p.transportadora ? ` (${p.transportadora})` : ""}: {p.codigoRastreio}</span>
                </>
              )}
              {p.devolucao && (
                <>
                  <br />
                  <strong>{DEVOLUCAO[p.devolucao] ?? p.devolucao}</strong>
                  {p.devolucaoResposta && <span className="suave"> — {p.devolucaoResposta}</span>}
                </>
              )}
            </span>
            <span>{SITUACAO[p.situacao] ?? p.situacao}</span>
            <span className="preco">{moeda(p.valorTotal)}</span>
            {p.podeDevolver && (
              <details className="devolver">
                <summary>Devolver pedido</summary>
                <form action={pedirDevolucao} className="formulario">
                  <input type="hidden" name="pedidoId" value={p.id} />
                  <label>
                    Motivo
                    <textarea name="motivo" required maxLength={250} rows={3} />
                  </label>
                  <button type="submit">Pedir devolução</button>
                </form>
              </details>
            )}
          </div>
        ))}
      </div>
      <nav className="paginacao" aria-label="Paginação">
        {!resultado.primeiraPagina && <Link href={`/meus-pedidos?pagina=${pagina - 1}`}>← Mais recentes</Link>}
        {!resultado.ultimaPagina && <Link href={`/meus-pedidos?pagina=${pagina + 1}`}>Mais antigos →</Link>}
      </nav>
    </div>
  );
}
