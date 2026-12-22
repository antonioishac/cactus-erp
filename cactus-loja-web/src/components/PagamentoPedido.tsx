"use client";
import { useRouter } from "next/navigation";
import { useCallback, useEffect, useRef, useState } from "react";
import { IcCartao, IcCheck, IcEscudo, IcPix } from "@/components/Icones";
import type { OpcaoParcela, PagamentoResposta } from "@/lib/pagamento";
import { moeda } from "@/lib/produto-util";
import { EVENTO_PAGAMENTO } from "@/lib/situacao";

const FORMAS = [
  { id: "PIX", nome: "PIX", Icone: IcPix },
  { id: "CARTAO_CREDITO", nome: "Cartão", Icone: IcCartao },
  { id: "BOLETO", nome: "Boleto", Icone: IcCartao },
] as const;

const mascaraCartao = (v: string) => v.replace(/\D/g, "").slice(0, 19).replace(/(\d{4})(?=\d)/g, "$1 ");
const mascaraValidade = (v: string) => {
  const d = v.replace(/\D/g, "").slice(0, 4);
  return d.length > 2 ? `${d.slice(0, 2)}/${d.slice(2)}` : d;
};

function luhn(n: string) {
  const d = n.replace(/\D/g, "");
  if (d.length < 13) return false;
  let soma = 0;
  for (let i = 0; i < d.length; i++) {
    let x = Number(d[d.length - 1 - i]);
    if (i % 2) x = x * 2 > 9 ? x * 2 - 9 : x * 2;
    soma += x;
  }
  return soma % 10 === 0;
}

function Copiar({ texto, rotulo }: { texto: string; rotulo: string }) {
  const [ok, setOk] = useState(false);
  return (
    <button
      type="button"
      className="botao bloco"
      onClick={async () => {
        try {
          await navigator.clipboard.writeText(texto);
        } catch {
          const ta = document.createElement("textarea");
          ta.value = texto;
          document.body.appendChild(ta);
          ta.select();
          document.execCommand("copy");
          ta.remove();
        }
        setOk(true);
        setTimeout(() => setOk(false), 2500);
      }}
    >
      {ok ? <><IcCheck width={18} height={18} /> Copiado!</> : rotulo}
    </button>
  );
}

/** Segundos restantes até `ate`; `null` antes da hidratação (evita divergência servidor/cliente). */
function useSegundosRestantes(ate: string | null | undefined): number | null {
  const [agora, setAgora] = useState<number | null>(null);
  useEffect(() => {
    setAgora(Date.now());
    const t = setInterval(() => setAgora(Date.now()), 1000);
    return () => clearInterval(t);
  }, []);
  if (agora === null || !ate) return null;
  return Math.max(0, Math.floor((new Date(ate).getTime() - agora) / 1000));
}

export const formatarContagem = (s: number) => `${String(Math.floor(s / 60)).padStart(2, "0")}:${String(s % 60).padStart(2, "0")}`;
/** Últimos minutos em que o aviso "PIX expirando" aparece. */
export const LIMITE_AVISO_PIX_SEGUNDOS = 5 * 60;

export function PagamentoPedido({ inicial, total, formaEscolhida, demo }: {
  inicial: PagamentoResposta | null;
  total: number;
  formaEscolhida: string;
  demo: boolean;
}) {
  const router = useRouter();
  const [pg, setPg] = useState<PagamentoResposta | null>(inicial);
  const [forma, setForma] = useState<string>(formaEscolhida || "PIX");
  const [erro, setErro] = useState("");
  const [enviando, setEnviando] = useState(false);
  const [opcoes, setOpcoes] = useState<OpcaoParcela[]>([]);
  const [parcelas, setParcelas] = useState(1);
  const [cartao, setCartao] = useState({ numero: "", titular: "", validade: "", cvv: "" });
  const [errosCartao, setErrosCartao] = useState<Record<string, string>>({});
  const chave = useRef(crypto.randomUUID?.() ?? String(Date.now()));

  // avisa o cabeçalho do pedido (fora deste componente) assim que a cobrança muda de situação
  useEffect(() => {
    if (pg?.situacao) window.dispatchEvent(new CustomEvent(EVENTO_PAGAMENTO, { detail: pg.situacao }));
  }, [pg?.situacao]);

  const restantePix = useSegundosRestantes(pg?.pix ? pg.expiraEm : null);
  const pixVencido = !!pg?.pix && pg.situacao === "PENDENTE" && restantePix === 0;
  const ativo = pg && ["PENDENTE", "EM_ANALISE"].includes(pg.situacao) && !pixVencido;
  const precisaPagar = !pg || pixVencido || ["RECUSADO", "EXPIRADO", "CANCELADO"].includes(pg.situacao);

  // polling enquanto aguarda: confirma sozinho quando o banco avisa
  useEffect(() => {
    if (!ativo) return;
    const t = setInterval(async () => {
      try {
        const r = await fetch("/api/pagamento", { cache: "no-store" });
        if (!r.ok) return;
        const novo: PagamentoResposta = await r.json();
        setPg((atual) => {
          if (atual && novo.situacao !== atual.situacao) router.refresh();
          return novo;
        });
      } catch {
        // rede instável: tenta no próximo ciclo
      }
    }, 4000);
    return () => clearInterval(t);
  }, [ativo, router]);

  // parcelas só fazem sentido para cartão com o pedido já criado
  useEffect(() => {
    if (!precisaPagar || forma !== "CARTAO_CREDITO") return;
    fetch("/api/pagamento/parcelamento", { cache: "no-store" })
      .then((r) => (r.ok ? r.json() : null))
      .then((d) => d?.opcoes && setOpcoes(d.opcoes))
      .catch(() => {});
  }, [precisaPagar, forma]);

  const iniciar = useCallback(async (corpo: Record<string, unknown>) => {
    setEnviando(true);
    setErro("");
    try {
      const r = await fetch("/api/pagamento", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ chave: chave.current, ...corpo }) });
      const d = await r.json();
      if (!r.ok) {
        setErro(d.erro ?? "Não foi possível processar o pagamento.");
        chave.current = crypto.randomUUID?.() ?? String(Date.now());
      } else {
        setPg(d);
        chave.current = crypto.randomUUID?.() ?? String(Date.now());
        if (d.situacao === "APROVADO" || d.situacaoPedido !== pg?.situacaoPedido) router.refresh();
      }
    } catch {
      setErro("Sem conexão. Verifique a internet e tente de novo.");
    } finally {
      setEnviando(false);
    }
  }, [pg?.situacaoPedido, router]);

  function pagar(e: React.FormEvent) {
    e.preventDefault();
    if (forma !== "CARTAO_CREDITO") return void iniciar({ forma });
    const er: Record<string, string> = {};
    if (!luhn(cartao.numero)) er.numero = "Número de cartão inválido.";
    if ((cartao.titular.trim().split(/\s+/).length < 2)) er.titular = "Nome como está no cartão.";
    const [mm, aa] = cartao.validade.split("/");
    const mes = Number(mm), ano = 2000 + Number(aa);
    if (!(mes >= 1 && mes <= 12) || !aa || aa.length !== 2 || ano < new Date().getFullYear()) er.validade = "Validade inválida.";
    if (!/^\d{3,4}$/.test(cartao.cvv)) er.cvv = "CVV com 3 ou 4 dígitos.";
    setErrosCartao(er);
    if (Object.keys(er).length) return;
    void iniciar({
      forma,
      parcelas,
      cartao: { numero: cartao.numero.replace(/\D/g, ""), titular: cartao.titular.trim().toUpperCase(), validadeMes: mes, validadeAno: ano, cvv: cartao.cvv },
    });
    setCartao((c) => ({ ...c, numero: "", cvv: "" })); // nada sensível fica no estado depois do envio
  }

  async function simular() {
    setEnviando(true);
    try {
      const r = await fetch("/api/pagamento/simular", { method: "POST" });
      if (!r.ok) setErro((await r.json()).erro ?? "Indisponível.");
      else {
        const g = await fetch("/api/pagamento", { cache: "no-store" });
        if (g.ok) setPg(await g.json());
        router.refresh();
      }
    } finally {
      setEnviando(false);
    }
  }

  const pixExpirado = pixVencido || (pg?.pix && pg.situacao === "EXPIRADO");
  if (pixExpirado) {
    return (
      <section className="caixa" aria-labelledby="pix-exp-t">
        <h2 id="pix-exp-t" style={{ display: "flex", gap: 8, alignItems: "center" }}><IcPix width={24} height={24} /> PIX expirado</h2>
        <p className="aviso" style={{ margin: 0 }} role="alert">O prazo deste código PIX terminou. Não pague por ele: gere um novo para concluir o pedido.</p>
        <button type="button" className="botao grande bloco" onClick={() => iniciar({ forma: "PIX" })} disabled={enviando}>
          {enviando ? "Gerando…" : "Gerar novo PIX"}
        </button>
        {erro && <p className="erro-campo" role="alert">{erro}</p>}
      </section>
    );
  }

  if (pg?.situacao === "APROVADO") {
    return (
      <section className="caixa" aria-live="polite" style={{ justifyItems: "center", textAlign: "center", padding: 32 }}>
        <span className="sucesso-ic"><IcCheck /></span>
        <h2>Pagamento confirmado!</h2>
        <p className="suave">
          {pg.cartao ? `Cartão ${pg.cartao.bandeira} final ${pg.cartao.finalCartao} em ${pg.cartao.parcelas}x de ${moeda(pg.cartao.valorParcela)}. ` : ""}
          Já estamos separando o seu pedido. Enviamos o comprovante para o seu e-mail.
        </p>
      </section>
    );
  }

  if (pg && pg.situacao === "EM_ANALISE") {
    return (
      <section className="caixa" role="status">
        <h2>Pagamento em análise</h2>
        <p className="suave">Estamos conferindo a transação por segurança. Normalmente leva poucos minutos e avisamos por e-mail.</p>
      </section>
    );
  }

  if (ativo && pg.pix) {
    return (
      <section className="caixa" aria-labelledby="pix-t">
        <h2 id="pix-t" style={{ display: "flex", gap: 8, alignItems: "center" }}><IcPix width={24} height={24} /> Pague com PIX</h2>
        <div className="pix-grid">
          <img src="/api/pagamento/qrcode" alt="QR Code do PIX" width={220} height={220} className="qr" />
          <div style={{ display: "grid", gap: 12 }}>
            <ol className="passos">
              <li>Abra o app do seu banco e escolha <strong>Pagar com PIX</strong>.</li>
              <li>Escaneie o QR Code ou use o <strong>PIX copia e cola</strong>.</li>
              <li>Confirme o valor de <strong>{moeda(pg.valor)}</strong>. A confirmação aparece aqui sozinha.</li>
            </ol>
            <code className="codigo" style={{ maxHeight: 84, overflow: "auto" }}>{pg.pix.copiaECola}</code>
            <Copiar texto={pg.pix.copiaECola} rotulo="Copiar código PIX" />
            {pg.expiraEm && restantePix !== null && (
              <>
                {restantePix <= LIMITE_AVISO_PIX_SEGUNDOS && (
                  <p className="aviso" style={{ margin: 0 }} role="alert" data-testid="aviso-pix-expirando">
                    PIX expirando: pague nos próximos <strong>{formatarContagem(restantePix)}</strong> ou gere um novo código.
                  </p>
                )}
                <p className="suave">O código expira em <strong data-testid="contagem-pix">{formatarContagem(restantePix)}</strong>. Aguardando o pagamento…</p>
              </>
            )}
          </div>
        </div>
        {demo && <button type="button" className="botao sec" onClick={simular} disabled={enviando}>Já paguei (demonstração)</button>}
        {erro && <p className="erro-campo" role="alert">{erro}</p>}
      </section>
    );
  }

  if (ativo && pg.boleto) {
    return (
      <section className="caixa" aria-labelledby="bol-t">
        <h2 id="bol-t">Boleto gerado</h2>
        <p className="suave">Vencimento em <strong>{new Date(pg.boleto.vencimento).toLocaleDateString("pt-BR", { timeZone: "America/Sao_Paulo" })}</strong> · valor {moeda(pg.valor)}. O pedido é liberado em até 2 dias úteis após o pagamento.</p>
        <code className="codigo">{pg.boleto.linhaDigitavel}</code>
        <Copiar texto={pg.boleto.linhaDigitavel.replace(/\D/g, "")} rotulo="Copiar linha digitável" />
        {demo && <button type="button" className="botao sec" onClick={simular} disabled={enviando}>Já paguei (demonstração)</button>}
        {erro && <p className="erro-campo" role="alert">{erro}</p>}
      </section>
    );
  }

  // sem pagamento ativo (pedido novo com cartão, recusado ou expirado): escolher e pagar
  return (
    <section className="caixa" aria-labelledby="pagar-t">
      <h2 id="pagar-t">{pg?.situacao === "RECUSADO" ? "Pagamento recusado" : pg?.situacao === "EXPIRADO" ? "Pagamento expirado" : "Finalize o pagamento"}</h2>
      {pg?.situacao === "RECUSADO" && <p className="aviso" style={{ margin: 0, background: "var(--perigo-fundo)", borderColor: "var(--perigo)" }} role="alert">{pg.motivoRecusa ?? "O emissor não autorizou a transação."} Você pode tentar outro cartão ou outra forma de pagamento.</p>}
      {pg?.situacao === "EXPIRADO" && <p className="suave">O prazo do pagamento anterior terminou. Gere um novo abaixo.</p>}
      <div role="tablist" aria-label="Forma de pagamento" className="abas-pag">
        {FORMAS.map(({ id, nome, Icone }) => (
          <button key={id} type="button" role="tab" aria-selected={forma === id} className={forma === id ? "ativa" : ""} onClick={() => { setForma(id); setErro(""); }}>
            <Icone width={20} height={20} /> {nome}
          </button>
        ))}
      </div>
      <form onSubmit={pagar} noValidate style={{ display: "grid", gap: 14 }}>
        {forma === "CARTAO_CREDITO" ? (
          <>
            <div className="campo">
              <label htmlFor="cc-num">Número do cartão</label>
              <input id="cc-num" value={cartao.numero} onChange={(e) => setCartao({ ...cartao, numero: mascaraCartao(e.target.value) })} inputMode="numeric" autoComplete="cc-number" placeholder="0000 0000 0000 0000" aria-invalid={!!errosCartao.numero} />
              {errosCartao.numero && <span className="erro-campo" role="alert">{errosCartao.numero}</span>}
            </div>
            <div className="campo">
              <label htmlFor="cc-nome">Nome impresso no cartão</label>
              <input id="cc-nome" value={cartao.titular} onChange={(e) => setCartao({ ...cartao, titular: e.target.value })} autoComplete="cc-name" aria-invalid={!!errosCartao.titular} />
              {errosCartao.titular && <span className="erro-campo" role="alert">{errosCartao.titular}</span>}
            </div>
            <div className="linha" style={{ alignItems: "start", flexWrap: "nowrap" }}>
              <div className="campo" style={{ flex: 1 }}>
                <label htmlFor="cc-val">Validade</label>
                <input id="cc-val" value={cartao.validade} onChange={(e) => setCartao({ ...cartao, validade: mascaraValidade(e.target.value) })} inputMode="numeric" autoComplete="cc-exp" placeholder="MM/AA" aria-invalid={!!errosCartao.validade} />
                {errosCartao.validade && <span className="erro-campo" role="alert">{errosCartao.validade}</span>}
              </div>
              <div className="campo" style={{ flex: 1 }}>
                <label htmlFor="cc-cvv">CVV</label>
                <input id="cc-cvv" value={cartao.cvv} onChange={(e) => setCartao({ ...cartao, cvv: e.target.value.replace(/\D/g, "").slice(0, 4) })} inputMode="numeric" autoComplete="cc-csc" placeholder="123" aria-invalid={!!errosCartao.cvv} />
                {errosCartao.cvv && <span className="erro-campo" role="alert">{errosCartao.cvv}</span>}
              </div>
            </div>
            <div className="campo">
              <label htmlFor="cc-parc">Parcelas</label>
              <select id="cc-parc" value={parcelas} onChange={(e) => setParcelas(Number(e.target.value))}>
                {(opcoes.length ? opcoes : [{ parcelas: 1, valorParcela: total, total, juros: 0, semJuros: true }]).map((o) => (
                  <option key={o.parcelas} value={o.parcelas}>
                    {o.parcelas}x de {moeda(o.valorParcela)} {o.semJuros ? "sem juros" : `(total ${moeda(o.total)})`}
                  </option>
                ))}
              </select>
            </div>
          </>
        ) : (
          <p className="suave">{forma === "PIX" ? "Geramos um QR Code e um código copia e cola, válidos por tempo limitado. A confirmação é automática." : "Geramos o boleto com vencimento em poucos dias. A liberação ocorre após a compensação."}</p>
        )}
        {erro && <p className="erro-campo" role="alert">{erro}</p>}
        <button type="submit" className="botao grande bloco" disabled={enviando}>
          {enviando ? "Processando…" : forma === "CARTAO_CREDITO" ? `Pagar ${moeda(opcoes.find((o) => o.parcelas === parcelas)?.total ?? total)}` : forma === "PIX" ? "Gerar PIX" : "Gerar boleto"}
        </button>
        <p className="suave" style={{ display: "flex", gap: 8, alignItems: "center" }}><IcEscudo width={18} height={18} /> Ambiente seguro. Os dados do cartão são tokenizados e não ficam guardados na loja.</p>
      </form>
    </section>
  );
}
