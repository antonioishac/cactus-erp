"use client";
import { useState } from "react";
import { moeda } from "@/lib/produto-util";
import { avisoFreteCupom, freteGratisPorCupom } from "@/lib/frete-cupom";

interface Opcao { servico: string; nome: string; valor: number; valorOriginal?: number; prazoDias: number; gratis?: boolean; gratisPorCupom?: boolean }

export const mascaraCep = (v: string) => {
  const d = v.replace(/\D/g, "").slice(0, 8);
  return d.length > 5 ? `${d.slice(0, 5)}-${d.slice(5)}` : d;
};

/** Cálculo de frete por CEP. `url` recebe o CEP (só dígitos) e devolve as opções ou {erro}. */
export function FreteCep({ base, titulo = "Calcular frete e prazo", extra = "", cupom = "" }: { base: string; titulo?: string; extra?: string; cupom?: string }) {
  const [cep, setCep] = useState("");
  const [estado, setEstado] = useState<"parado" | "carregando">("parado");
  const [opcoes, setOpcoes] = useState<Opcao[] | null>(null);
  const [falta, setFalta] = useState<{ falta: number; acima: number } | null>(null);
  const [erro, setErro] = useState("");

  async function calcular(e: React.FormEvent) {
    e.preventDefault();
    const d = cep.replace(/\D/g, "");
    if (d.length !== 8) return setErro("Informe um CEP com 8 dígitos.");
    setErro("");
    setEstado("carregando");
    try {
      const r = await fetch(`${base}${d}${extra}${cupom ? `&cupom=${encodeURIComponent(cupom)}` : ""}`);
      const corpo = await r.json();
      if (!r.ok) {
        setOpcoes(null);
        setErro(corpo.erro ?? "Não foi possível calcular o frete.");
      } else {
        setOpcoes(corpo.opcoes ?? corpo);
        setFalta(corpo.faltaParaFreteGratis > 0 ? { falta: corpo.faltaParaFreteGratis, acima: corpo.freteGratisAcima } : null);
      }
    } catch {
      setErro("Sem conexão. Tente novamente.");
    } finally {
      setEstado("parado");
    }
  }

  return (
    <div className="frete-cep">
      <strong>{titulo}</strong>
      <form onSubmit={calcular} noValidate>
        <input value={cep} onChange={(e) => setCep(mascaraCep(e.target.value))} inputMode="numeric" placeholder="00000-000" aria-label="CEP" autoComplete="postal-code" aria-invalid={!!erro} aria-describedby="frete-erro" />
        <button type="submit" className="botao sec" disabled={estado === "carregando"}>{estado === "carregando" ? "Calculando…" : "Calcular"}</button>
      </form>
      <a className="suave" href="https://buscacepinter.correios.com.br/app/endereco/index.php" target="_blank" rel="noreferrer">Não sei meu CEP</a>
      <div id="frete-erro" role="status" aria-live="polite">
        {erro && <p className="erro-campo">{erro}</p>}
        {opcoes?.map((o) => (
          <div key={o.servico} className="opcao-frete">
            <span>{o.nome}{o.prazoDias > 0 && <span className="suave"> · até {o.prazoDias} {o.prazoDias === 1 ? "dia útil" : "dias úteis"}</span>}</span>
            <strong style={o.valor === 0 ? { color: "var(--ok)" } : undefined}>{(o.gratis || freteGratisPorCupom(o, cupom)) && o.valorOriginal ? <span className="riscado">{moeda(o.valorOriginal)}</span> : null}{o.valor === 0 ? "Grátis" : moeda(o.valor)}</strong>
          </div>
        ))}
        {opcoes && avisoFreteCupom(opcoes, cupom) && <p style={{ marginTop: 6, color: "var(--ok)" }}><strong>{avisoFreteCupom(opcoes, cupom)}</strong></p>}
        {opcoes && falta && <p className="suave" style={{ marginTop: 6 }}>Faltam <strong>{moeda(falta.falta)}</strong> para frete grátis (compras acima de {moeda(falta.acima)}).</p>}
        {opcoes?.length === 0 && <p className="suave">Nenhuma opção de entrega para este CEP.</p>}
      </div>
    </div>
  );
}
