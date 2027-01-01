import { detalheItem } from "@/lib/produto-util";
import Link from "next/link";
import { redirect } from "next/navigation";
import { avaliar, excluirConta, pedirDevolucao, sair } from "@/lib/acoes";
import { moeda } from "@/lib/api";
import { COOKIE_CONTA, ErroApi, chamar, lerCookie } from "@/lib/carrinho";
import { subdominio } from "@/lib/loja-do-host";
import { rotuloSituacao } from "@/lib/situacao";

interface MeuPedido {
  id: number;
  dataCriacao: string;
  situacao: string;
  etapa?: string | null;
  servicoFrete?: string | null;
  valorTotal: number;
  formaPagamento?: string | null;
  transportadora: string | null;
  codigoRastreio: string | null;
  itens: { id: number; nome: string; quantidade: number; valorTotal: number; produtoId: number | null; podeAvaliar: boolean; opcoes?: { grupo: string; nome: string }[]; observacao?: string | null; trocas?: { varianteId: number; descricao: string }[] }[];
  podeDevolver: boolean;
  devolucao: string | null;
  devolucaoResposta: string | null;
  codigoVale: string | null;
  codigoRastreioTroca: string | null;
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
        <Link href="/vantagens" className="botao sec">Minhas vantagens</Link>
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
              {p.itens.map((i) => `${Number(i.quantidade)}× ${i.nome}${detalheItem(i) ? ` (${detalheItem(i)})` : ""}`).join(", ")}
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
                  {p.codigoRastreioTroca && <span> Produto novo enviado, rastreio: <strong>{p.codigoRastreioTroca}</strong></span>}
                  {p.codigoVale && (
                    <span>
                      {" "}
                      Seu vale-troca: <strong>{p.codigoVale}</strong> (uso único; informe no carrinho da próxima compra)
                    </span>
                  )}
                </>
              )}
            </span>
            <span>{rotuloSituacao(p.situacao, p.etapa, p.servicoFrete === "RETIRADA_NA_LOJA", p.formaPagamento === "DINHEIRO" || p.formaPagamento === "MAQUININHA")}</span>
            <span className="preco">{moeda(p.valorTotal)}</span>
            {p.itens
              .filter((i, indice) => i.podeAvaliar && p.itens.findIndex((x) => x.produtoId === i.produtoId) === indice)
              .map((i) => (
                <details key={i.produtoId} className="devolver">
                  <summary>Avaliar {i.nome}</summary>
                  <form action={avaliar} className="formulario">
                    <input type="hidden" name="pedidoId" value={p.id} />
                    <input type="hidden" name="produtoId" value={i.produtoId!} />
                    <label>
                      Nota
                      <select name="nota" defaultValue="5">
                        {[5, 4, 3, 2, 1].map((n) => (
                          <option key={n} value={n}>{"★".repeat(n)}</option>
                        ))}
                      </select>
                    </label>
                    <label>
                      Comentário (opcional; aparece na loja com o seu primeiro nome, podendo passar antes pela aprovação dela)
                      <textarea name="comentario" maxLength={500} rows={3} />
                    </label>
                    <button type="submit">Publicar avaliação</button>
                  </form>
                </details>
              ))}
            {p.podeDevolver && (
              <details className="devolver">
                <summary>{p.itens.some((i) => i.trocas?.length) ? "Trocar ou devolver produtos" : "Devolver produtos"}</summary>
                <form action={pedirDevolucao} className="formulario">
                  <input type="hidden" name="pedidoId" value={p.id} />
                  {p.itens.some((i) => i.trocas?.length) && (
                    <p className="suave">
                      Para trocar, escolha a nova opção em cada produto que for enviar. Sem escolher, você pede a devolução com reembolso.
                    </p>
                  )}
                  {p.itens.map((i) => (
                    <div key={i.id} className="formulario">
                      <label>
                        {i.nome} — quantidade a enviar de volta (de {Number(i.quantidade)})
                        <input
                          type="number"
                          name={`item-${i.id}`}
                          min={0}
                          max={Number(i.quantidade)}
                          step={Number.isInteger(Number(i.quantidade)) ? 1 : "any"}
                          defaultValue={Number(i.quantidade)}
                        />
                      </label>
                      {!!i.trocas?.length && (
                        <label>
                          Trocar {i.nome} por
                          <select name={`troca-${i.id}`} defaultValue="">
                            <option value="">Não trocar (reembolso)</option>
                            {i.trocas.map((t) => (
                              <option key={t.varianteId} value={t.varianteId}>{t.descricao}</option>
                            ))}
                          </select>
                        </label>
                      )}
                    </div>
                  ))}
                  <label>
                    Motivo
                    <textarea name="motivo" required maxLength={250} rows={3} />
                  </label>
                  <button type="submit">Enviar pedido à loja</button>
                </form>
              </details>
            )}
          </div>
        ))}
      </div>
      <details className="devolver">
        <summary>Meus dados e privacidade</summary>
        <p className="suave">
          Você pode baixar tudo o que guardamos sobre você ou excluir sua conta. Os pedidos concluídos continuam
          guardados, sem o seu nome, e-mail, telefone e CPF, porque a lei fiscal exige.
        </p>
        <a href="/meus-dados" download>Baixar meus dados</a>
        <form action={excluirConta} className="formulario">
          <button type="submit" className="discreto">Excluir minha conta</button>
        </form>
      </details>
      <nav className="paginacao" aria-label="Paginação">
        {!resultado.primeiraPagina && <Link href={`/meus-pedidos?pagina=${pagina - 1}`}>← Mais recentes</Link>}
        {!resultado.ultimaPagina && <Link href={`/meus-pedidos?pagina=${pagina + 1}`}>Mais antigos →</Link>}
      </nav>
    </div>
  );
}
