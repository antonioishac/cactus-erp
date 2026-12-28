"use client";
import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import { finalizar } from "@/lib/acoes";
import { moeda } from "@/lib/produto-util";
import { avisoFreteCupom, cupomNormalizado, freteGratisPorCupom } from "@/lib/frete-cupom";
import { cepValido, cpfValido, emailValido, mascaraCep, mascaraCpf, mascaraTelefone, soDigitos, telefoneValido } from "@/lib/validacao";
import type { Entrega } from "@/lib/api";
import { IcCartao, IcCheck, IcEscudo, IcPix } from "@/components/Icones";

interface Opcao { servico: string; nome: string; valor: number; valorOriginal?: number; prazoDias: number; gratisPorCupom?: boolean }
interface Item { id: number; nome: string; sku: string; quantidade: number; valorTotal: number; detalhe?: string }
type Dados = Record<string, string>;

const ETAPAS = ["Identificação", "Entrega", "Pagamento", "Revisão"];
const NA_ENTREGA = [
  { id: "DINHEIRO", nome: "Dinheiro na entrega", info: "Pague ao receber; informe se precisa de troco", Icone: IcCartao },
  { id: "MAQUININHA", nome: "Cartão na entrega (maquininha)", info: "Pague na maquininha ao receber", Icone: IcCartao },
];
const PAGAMENTOS = [
  { id: "PIX", nome: "PIX", info: "Aprovação imediata, QR Code e copia e cola", Icone: IcPix },
  { id: "CARTAO_CREDITO", nome: "Cartão de crédito", info: "Parcele em até 12x (juros conforme a loja)", Icone: IcCartao },
  { id: "BOLETO", nome: "Boleto bancário", info: "Compensa em até 2 dias úteis", Icone: IcCartao },
];

export function CheckoutFluxo({ fechada, itens, subtotal, combo, digitado, cepInicial, opcoesIniciais, erroFrete, entrega, naEntrega, credito, indicacao }: {
  credito?: number;
  indicacao?: boolean;
  naEntrega?: boolean;
  entrega?: Entrega | null;
  fechada?: boolean;
  itens: Item[];
  subtotal: number;
  /** Desconto dos combos, calculado pela API. */
  combo: number;
  digitado: Dados;
  cepInicial: string;
  opcoesIniciais: Opcao[];
  erroFrete: string;
}) {
  const [js, setJs] = useState(false);
  const [etapa, setEtapa] = useState(digitado.nome && digitado.email ? 3 : 0);
  const [d, setD] = useState<Dados>({ formaPagamento: "PIX", ...digitado, cep: mascaraCep(cepInicial) });
  const [erros, setErros] = useState<Dados>({});
  const [opcoes, setOpcoes] = useState<Opcao[]>(opcoesIniciais);
  const [freteErro, setFreteErro] = useState(erroFrete);
  const [carregandoFrete, setCarregandoFrete] = useState(false);
  const [enviando, setEnviando] = useState(false);
  const topo = useRef<HTMLHeadingElement>(null);
  const ultimoCep = useRef(cepInicial);

  useEffect(() => setJs(true), []);
  // CEP completo (digitado ou colado) já calcula frete e preenche o endereço.
  useEffect(() => {
    if (cepValido(d.cep ?? "")) void buscarCep(d.cep ?? "");
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [d.cep]);

  const pagamentos = naEntrega ? [...PAGAMENTOS, ...NA_ENTREGA] : PAGAMENTOS;
  const set = (k: string, v: string) => setD((a) => ({ ...a, [k]: v }));
  const retirada = d.servicoFrete === "RETIRADA_NA_LOJA";
  const escolhida = opcoes.find((o) => o.servico === d.servicoFrete);
  const frete = escolhida?.valor ?? 0;

  const bairros = entrega?.bairros ?? [];
  const porBairro = !!entrega?.somenteBairro && bairros.length > 0;
  const bairroTaxa = bairros.find((b) => b.bairro === d.bairro);
  const minutos = (servico: string) => servico === "RETIRADA_NA_LOJA" ? entrega?.tempoRetiradaMin
    : servico === "ENTREGA_BAIRRO" ? bairroTaxa?.tempoMinutos ?? entrega?.tempoEntregaMin : null;
  const faltaMinimo = Math.max(0, (entrega?.pedidoMinimo ?? 0) - subtotal);
  const cupomAtual = cupomNormalizado(d.cupom);
  // Loja com taxa por bairro: recota ao escolher o bairro (e já na abertura, para oferecer a retirada sem CEP).
  useEffect(() => {
    if (porBairro || bairroTaxa) void cotar(d.cep ?? "");
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [bairroTaxa?.bairro]);
  const ultimoCupom = useRef(cupomAtual);
  // Cupom alterado com CEP já calculado: recota o frete (a API só simula, não consome o cupom).
  useEffect(() => {
    if (ultimoCupom.current === cupomAtual) return;
    const t = setTimeout(() => {
      ultimoCupom.current = cupomAtual;
      if (cepValido(d.cep ?? "")) { ultimoCep.current = ""; void buscarCep(d.cep ?? ""); }
      else if (porBairro) void cotar("");
    }, 600);
    return () => clearTimeout(t);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [cupomAtual]);

  async function cotar(valorCep: string) {
    const q = new URLSearchParams({ cep: soDigitos(valorCep) });
    if (bairroTaxa) q.set("bairro", bairroTaxa.bairro);
    if (porBairro) q.set("porBairro", "1");
    if (cupomAtual) q.set("cupom", cupomAtual);
    setCarregandoFrete(true);
    setFreteErro("");
    const fr = await fetch(`/api/frete?${q}`).then(async (r) => ({ ok: r.ok, corpo: await r.json() })).catch(() => null);
    setCarregandoFrete(false);
    if (fr?.ok) {
      const lista: Opcao[] = fr.corpo.opcoes ?? fr.corpo;
      setOpcoes(lista);
      setD((a) => ({ ...a, servicoFrete: lista.some((o) => o.servico === "ENTREGA_BAIRRO") ? "ENTREGA_BAIRRO" : lista.some((o) => o.servico === a.servicoFrete) ? a.servicoFrete : "" }));
    } else {
      setOpcoes([]);
      setFreteErro(fr?.corpo?.erro ?? "Não foi possível calcular o frete agora.");
    }
  }

  async function buscarCep(valor: string) {
    const dig = soDigitos(valor);
    if (dig.length !== 8 || dig === ultimoCep.current) return;
    ultimoCep.current = dig;
    const [, end] = await Promise.all([
      cotar(dig),
      fetch(`/api/cep?cep=${dig}`).then((r) => r.json()).catch(() => ({})),
    ]);
    setD((a) => ({
      ...a,
      logradouro: a.logradouro || end.logradouro || "",
      bairro: a.bairro || end.bairro || "",
      municipio: a.municipio || end.municipio || "",
      uf: a.uf || end.uf || "",
    }));
  }

  function validar(passo: number): Dados {
    const e: Dados = {};
    if (passo === 0) {
      if ((d.nome ?? "").trim().split(/\s+/).filter(Boolean).length < 2) e.nome = "Informe nome e sobrenome.";
      if (!emailValido(d.email ?? "")) e.email = "Informe um e-mail válido.";
      if (d.cpf && !cpfValido(d.cpf)) e.cpf = "CPF inválido. Confira os números.";
      if (d.telefone && !telefoneValido(d.telefone)) e.telefone = "Informe DDD + número.";
    }
    if (passo === 1) {
      if (!cepValido(d.cep ?? "") && !retirada && (!porBairro || d.cep)) e.cep = "Informe um CEP com 8 dígitos.";
      else if (!d.servicoFrete) e.servicoFrete = opcoes.length ? "Escolha a forma de entrega." : "Calcule as opções de entrega pelo CEP.";
      if (d.servicoFrete && !retirada) {
        if (!d.logradouro?.trim()) e.logradouro = "Informe a rua.";
        if (!d.numero?.trim()) e.numero = "Informe o número.";
        if (!d.bairro?.trim()) e.bairro = "Informe o bairro.";
        if (!d.municipio?.trim()) e.municipio = "Informe a cidade.";
        if (!/^[A-Za-z]{2}$/.test(d.uf ?? "")) e.uf = "UF com 2 letras.";
      }
    }
    return e;
  }

  function avancar() {
    const e = validar(etapa);
    setErros(e);
    if (Object.keys(e).length) {
      requestAnimationFrame(() => (document.querySelector("[aria-invalid='true']") as HTMLElement | null)?.focus());
      return;
    }
    setEtapa((x) => x + 1);
    topo.current?.scrollIntoView({ behavior: "smooth", block: "start" });
  }

  const voltar = () => {
    setEtapa((x) => Math.max(0, x - 1));
    topo.current?.scrollIntoView({ behavior: "smooth", block: "start" });
  };

  type Extra = { cls?: string; tipo?: string; mascara?: (v: string) => string; auto?: string; obrigatorio?: boolean; inputMode?: "numeric" | "text" | "email" | "tel"; maxLength?: number; onBlur?: () => void };
  // Função de renderização (não componente): evita remontar o input a cada tecla e perder o foco.
  const campo = (nome: string, rotulo: string, { cls = "c3", tipo = "text", mascara, auto, obrigatorio = true, ...resto }: Extra = {}) => (
    <div className={`campo ${cls}`} key={nome}>
      <label htmlFor={`c-${nome}`}>{rotulo}{!obrigatorio && <span className="suave"> (opcional)</span>}</label>
      <input id={`c-${nome}`} name={nome} type={tipo} value={d[nome] ?? ""} autoComplete={auto} aria-invalid={erros[nome] ? true : undefined} aria-describedby={erros[nome] ? `e-${nome}` : undefined}
        onChange={(e) => { set(nome, mascara ? mascara(e.target.value) : e.target.value); if (erros[nome]) setErros((x) => ({ ...x, [nome]: "" })); }} {...resto} />
      {erros[nome] && <span id={`e-${nome}`} className="erro-campo" role="alert">{erros[nome]}</span>}
    </div>
  );

  const painel = (n: number) => !js || etapa === n;

  return (
    <div className="duas-col">
      <form action={finalizar} onSubmit={() => setEnviando(true)} noValidate>
        <h1 ref={topo} tabIndex={-1} style={{ marginBottom: 20, scrollMarginTop: 150 }}>Finalizar compra</h1>
        {js && (
          <ol className="etapas" aria-label="Etapas do checkout">
            {ETAPAS.map((nome, i) => (
              <li key={nome} className={i < etapa ? "feita" : i === etapa ? "atual" : ""} aria-current={i === etapa ? "step" : undefined}>
                <span className="num">{i < etapa ? <IcCheck width={16} height={16} /> : i + 1}</span>
                <span className="rot">{nome}</span>
              </li>
            ))}
          </ol>
        )}

        {/* Todos os campos ficam no DOM (só escondidos) para o envio levar tudo. */}
        <input type="hidden" name="servicoFrete" value={d.servicoFrete ?? ""} />

        <section className="caixa etapa-painel" hidden={!painel(0)} aria-labelledby="t0" style={{ marginBottom: 16 }}>
          <h2 id="t0" style={{ fontSize: "1.2rem" }}>1. Seus dados</h2>
          <div className="grade-form">
            {campo("nome", "Nome completo", { cls: "c6", auto: "name", maxLength: 120 })}
            {campo("email", "E-mail", { tipo: "email", cls: "c3 m2", auto: "email", inputMode: "email", maxLength: 120 })}
            {campo("telefone", "Celular", { cls: "c3 m2", auto: "tel", mascara: mascaraTelefone, inputMode: "tel", obrigatorio: false, maxLength: 15 })}
            {campo("cpf", "CPF para a nota fiscal", { cls: "c3 m2", mascara: mascaraCpf, inputMode: "numeric", obrigatorio: false, maxLength: 14 })}
          </div>
          <p className="suave">Usamos seus dados só para processar o pedido e avisar sobre a entrega.</p>
        </section>

        <section className="caixa etapa-painel" hidden={!painel(1)} aria-labelledby="t1" style={{ marginBottom: 16 }}>
          <h2 id="t1" style={{ fontSize: "1.2rem" }}>2. Entrega</h2>
          <div className="grade-form">
            {bairros.length > 0 && (
              <div className="campo c6">
                <label htmlFor="c-bairro-taxa">{porBairro ? "Bairro (para entrega)" : "Bairro com taxa fixa"}</label>
                <select id="c-bairro-taxa" value={bairroTaxa?.bairro ?? ""} onChange={(e) => set("bairro", e.target.value)}>
                  <option value="">{porBairro ? "Escolha o bairro" : "Outro bairro"}</option>
                  {bairros.map((b) => <option key={b.bairro} value={b.bairro}>{b.bairro} · {b.taxa === 0 ? "Grátis" : moeda(b.taxa)}</option>)}
                </select>
              </div>
            )}
            {campo("cep", "CEP", { cls: "c3 m2", auto: "postal-code", mascara: mascaraCep, inputMode: "numeric", maxLength: 9, onBlur: () => buscarCep(d.cep ?? ""), obrigatorio: !porBairro && !retirada })}
          </div>
          {carregandoFrete && <p className="suave" role="status">Calculando opções de entrega…</p>}
          {freteErro && <p className="erro-campo" role="alert">{freteErro}</p>}
          {avisoFreteCupom(opcoes, cupomAtual) && <p role="status" style={{ color: "var(--ok)" }}><strong>{avisoFreteCupom(opcoes, cupomAtual)}</strong></p>}
          {opcoes.length > 0 && (
            <fieldset style={{ border: 0, padding: 0, margin: 0, display: "grid", gap: 10 }}>
              <legend style={{ fontWeight: 650, marginBottom: 8 }}>Como você quer receber?</legend>
              {opcoes.map((o) => (
                <label key={o.servico} className="cartao-opcao">
                  <input type="radio" name="frete-opcao" checked={d.servicoFrete === o.servico} onChange={() => { set("servicoFrete", o.servico); setErros((x) => ({ ...x, servicoFrete: "" })); }} />
                  <span className="corpo">
                    <strong>{o.nome}</strong>
                    <span className="suave">{o.prazoDias > 0 ? `Chega em até ${o.prazoDias} ${o.prazoDias === 1 ? "dia útil" : "dias úteis"}` : minutos(o.servico) ? `Cerca de ${minutos(o.servico)} min` : "Sem prazo de entrega"}</span>
                  </span>
                  <span className="valor" style={o.valor === 0 ? { color: "var(--ok)" } : undefined}>{freteGratisPorCupom(o, cupomAtual) && o.valorOriginal ? <span className="riscado">{moeda(o.valorOriginal)}</span> : null}{o.valor === 0 ? "Grátis" : moeda(o.valor)}</span>
                </label>
              ))}
              {erros.servicoFrete && <span className="erro-campo" role="alert">{erros.servicoFrete}</span>}
            </fieldset>
          )}
          {erros.cep && <span className="erro-campo" role="alert">{erros.cep}</span>}
                    <div className="grade-form" hidden={retirada || (js && !d.servicoFrete)}>
            {campo("logradouro", "Rua", { cls: "c4 m2", auto: "address-line1", obrigatorio: !retirada, maxLength: 150 })}
            {campo("numero", "Número", { cls: "c2 m2", obrigatorio: !retirada, maxLength: 20 })}
            {campo("complemento", "Complemento", { cls: "c3 m2", auto: "address-line2", obrigatorio: false, maxLength: 60 })}
            {porBairro && bairroTaxa ? <input type="hidden" name="bairro" value={bairroTaxa.bairro} /> : campo("bairro", "Bairro", { cls: "c3 m2", obrigatorio: !retirada, maxLength: 80 })}
            {campo("municipio", "Cidade", { cls: "c4 m2", auto: "address-level2", obrigatorio: !retirada, maxLength: 80 })}
            {campo("uf", "UF", { cls: "c2 m2", auto: "address-level1", mascara: (v) => v.toUpperCase().slice(0, 2), obrigatorio: !retirada, maxLength: 2 })}
          </div>
          {retirada && <p className="aviso" style={{ margin: 0 }}>Retirada na loja: não precisa informar endereço.</p>}
        </section>

        <section className="caixa etapa-painel" hidden={!painel(2)} aria-labelledby="t2" style={{ marginBottom: 16 }}>
          <h2 id="t2" style={{ fontSize: "1.2rem" }}>3. Pagamento</h2>
          <fieldset style={{ border: 0, padding: 0, margin: 0, display: "grid", gap: 10 }}>
            <legend className="so-leitor">Forma de pagamento</legend>
            {pagamentos.map(({ id, nome, info, Icone }) => (
              <label key={id} className="cartao-opcao">
                <input type="radio" name="formaPagamento" value={id} checked={d.formaPagamento === id} onChange={() => set("formaPagamento", id)} />
                <Icone width={26} height={26} style={{ color: "var(--marca-texto)" }} />
                <span className="corpo"><strong>{nome}</strong><span className="suave">{info}</span></span>
              </label>
            ))}
          </fieldset>
          {naEntrega && d.formaPagamento === "DINHEIRO" && (
            <div className="campo">
              <label htmlFor="c-troco">Troco para quanto? <span className="suave">(opcional)</span></label>
              <input id="c-troco" name="trocoPara" value={d.trocoPara ?? ""} onChange={(e) => set("trocoPara", e.target.value)} inputMode="decimal" maxLength={10} style={{ maxWidth: 160 }} />
            </div>
          )}
          <div className="campo">
            <label htmlFor="c-cupom">Cupom de desconto <span className="suave">(opcional)</span></label>
            <input id="c-cupom" name="cupom" value={d.cupom ?? ""} onChange={(e) => set("cupom", e.target.value.toUpperCase())} maxLength={30} autoComplete="off" style={{ maxWidth: 260 }} />
          </div>
          {!!credito && credito > 0 && (
            <div className="campo">
              <label><input type="checkbox" name="usarSaldo" checked={d.usarSaldo === "on"} onChange={(e) => set("usarSaldo", e.target.checked ? "on" : "")} /> Usar meu crédito de {moeda(credito)} (o desconto aparece no total do pedido)</label>
            </div>
          )}
          {indicacao && (
            <div className="campo">
              <label htmlFor="c-indicacao">Código de indicação <span className="suave">(só na primeira compra)</span></label>
              <input id="c-indicacao" name="codigoIndicacao" value={d.codigoIndicacao ?? ""} onChange={(e) => set("codigoIndicacao", e.target.value.toUpperCase())} maxLength={12} autoComplete="off" style={{ maxWidth: 260 }} />
            </div>
          )}
          <p className="suave" style={{ display: "flex", gap: 8, alignItems: "center" }}><IcEscudo width={18} height={18} /> Os dados de pagamento são tratados pelo provedor; a loja não guarda cartão.</p>
        </section>

        <section className="caixa etapa-painel revisao" hidden={!painel(3)} aria-labelledby="t3" style={{ marginBottom: 16 }}>
          <h2 id="t3" style={{ fontSize: "1.2rem" }}>4. Revise e confirme</h2>
          <dl>
            <dt>Cliente</dt><dd>{d.nome}<br /><span className="suave">{d.email}{d.telefone ? ` · ${d.telefone}` : ""}{d.cpf ? ` · CPF ${d.cpf}` : ""}</span></dd>
            <dt>Entrega</dt>
            <dd>
              {escolhida ? `${escolhida.nome} · ${escolhida.valor === 0 ? "Grátis" : moeda(escolhida.valor)}` : "—"}
              {!retirada && d.logradouro && <><br /><span className="suave">{d.logradouro}, {d.numero}{d.complemento ? ` — ${d.complemento}` : ""} · {d.bairro} · {d.municipio}/{d.uf} · CEP {d.cep}</span></>}
              {retirada && <><br /><span className="suave">Retirada na loja</span></>}
            </dd>
            <dt>Pagamento</dt><dd>{pagamentos.find((p) => p.id === d.formaPagamento)?.nome}{d.cupom ? ` · cupom ${d.cupom}` : ""}</dd>
          </dl>
          <p className="suave">Ao confirmar, você concorda com a compra dos itens ao lado. O cupom e promoções são conferidos neste momento.</p>
        </section>

        {faltaMinimo > 0 && <p className="erro-campo" role="alert">Pedido mínimo de {moeda(entrega!.pedidoMinimo!)}: faltam {moeda(faltaMinimo)}.</p>}
        {js ? (
          <div className="nav-etapas">
            {etapa > 0 ? <button type="button" className="botao sec" onClick={voltar}>← Voltar</button> : <Link href="/carrinho" className="botao sec">← Carrinho</Link>}
            {etapa < 3 ? (
              <button key="continuar" type="button" className="botao grande" onClick={avancar}>Continuar</button>
            ) : (
              <button key="confirmar" type="submit" className="botao grande" disabled={enviando || fechada || faltaMinimo > 0}>{enviando ? "Confirmando…" : "Confirmar pedido"}</button>
            )}
          </div>
        ) : (
          <button type="submit" className="botao grande bloco" disabled={fechada || faltaMinimo > 0}>Confirmar pedido</button>
        )}
      </form>

      <aside className="resumo" aria-label="Resumo do pedido">
        <div className="caixa">
          <h2 style={{ fontSize: "1.15rem" }}>Seu pedido</h2>
          <ul style={{ listStyle: "none", margin: 0, padding: 0, display: "grid", gap: 10 }}>
            {itens.map((i) => (
              <li key={i.id} className="linha" style={{ justifyContent: "space-between", flexWrap: "nowrap", alignItems: "flex-start" }}>
                <span style={{ minWidth: 0 }}>{i.quantidade}× {i.nome}<br /><span className="suave">{i.detalhe ? `${i.detalhe} · ` : ""}{i.sku}</span></span>
                <strong>{moeda(i.valorTotal)}</strong>
              </li>
            ))}
          </ul>
          <dl>
            <div><dt>Subtotal</dt><dd>{moeda(subtotal)}</dd></div>
            <div><dt>Frete</dt><dd>{escolhida ? (frete === 0 ? "Grátis" : moeda(frete)) : "a calcular"}{escolhida && freteGratisPorCupom(escolhida, cupomAtual) && escolhida.valorOriginal ? <span className="riscado" style={{ marginLeft: 6, marginRight: 0 }}>{moeda(escolhida.valorOriginal)}</span> : null}</dd></div>
            {combo > 0 && <div><dt>Desconto de combo</dt><dd>-{moeda(combo)}</dd></div>}
            <div className="tot"><dt>Total</dt><dd>{moeda(subtotal - combo + frete)}</dd></div>
          </dl>
          <p className="suave">Valor final confirmado pelo servidor, com promoções e cupom.</p>
        </div>
      </aside>
    </div>
  );
}
