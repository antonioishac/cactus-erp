import Link from "next/link";
import { redirect } from "next/navigation";
import { resgatarPontos } from "@/lib/acoes";
import { moeda } from "@/lib/api";
import { COOKIE_CONTA, lerCookie } from "@/lib/carrinho";
import { saldoFidelidade } from "@/lib/fidelidade";

export const metadata = { title: "Minhas vantagens", robots: { index: false } };

export default async function VantagensPage() {
  const sessao = await lerCookie(COOKIE_CONTA);
  if (!sessao) redirect("/entrar");
  const s = await saldoFidelidade(sessao);
  if (!s) redirect("/entrar");
  const p = s.programa;

  return (
    <div className="detalhe">
      <h1>Minhas vantagens</h1>
      <section className="caixa" style={{ marginBottom: 16 }}>
        <p><strong>Crédito para usar:</strong> {moeda(s.credito)}</p>
        {p.pontosAtivo && <p><strong>Pontos:</strong> {s.pontos}</p>}
        {p.pontosAtivo && s.pontos >= p.resgateMinimo && (
          <form action={resgatarPontos}>
            <input type="hidden" name="pontos" value={s.pontos} />
            <button type="submit" className="botao sec">Trocar {s.pontos} pontos por crédito</button>
          </form>
        )}
        {p.selosAtivo && <p><strong>Cartão de selos:</strong> {s.selos} de {p.selosNecessarios} (prêmio: {moeda(p.seloPremio)})</p>}
        {p.cashbackAtivo && <p>Cashback de {p.cashbackPercentual}% em cada pedido entregue.</p>}
        {s.codigoIndicacao && (
          <p><strong>Indique um amigo:</strong> seu código é <code>{s.codigoIndicacao}</code>. Na primeira compra dele, você ganha {moeda(p.indicacaoBonusIndicador)} e ele {moeda(p.indicacaoBonusIndicado)}.</p>
        )}
      </section>
      <section className="caixa">
        <h2>Extrato</h2>
        {s.extrato.length === 0 && <p className="suave">Nenhum lançamento ainda.</p>}
        <ul>
          {s.extrato.map((l, i) => (
            <li key={i}>
              {new Date(l.criadoEm).toLocaleDateString("pt-BR", { timeZone: "America/Sao_Paulo" })} · {l.descricao}:{" "}
              {l.carteira === "CREDITO" ? moeda(l.valor) : `${l.valor} ${l.carteira.toLowerCase()}`}
            </li>
          ))}
        </ul>
      </section>
      <p><Link href="/meus-pedidos">← Meus pedidos</Link></p>
    </div>
  );
}
