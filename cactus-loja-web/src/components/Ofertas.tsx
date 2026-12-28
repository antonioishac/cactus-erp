import type { Oferta } from "@/lib/api";
import { adicionarCombo } from "@/lib/acoes";

const moeda = (v: number) => v.toLocaleString("pt-BR", { style: "currency", currency: "BRL" });
const DIAS = ["seg", "ter", "qua", "qui", "sex", "sáb", "dom"];

function quando(o: Oferta) {
  const dias = o.diasSemana.length ? o.diasSemana.map((d) => DIAS[d - 1]).join(", ") : "todos os dias";
  return o.horaInicio && o.horaFim ? `${dias}, das ${o.horaInicio.slice(0, 5)} às ${o.horaFim.slice(0, 5)}` : dias;
}

/** Preço por horário e combos da loja. */
export function Ofertas({ ofertas }: { ofertas: Oferta[] }) {
  if (ofertas.length === 0) return null;
  return (
    <section className="secao" aria-labelledby="combos-t">
      <div className="secao-cab"><h2 id="combos-t">Combos e horários especiais</h2></div>
      <div style={{ display: "grid", gap: 12, gridTemplateColumns: "repeat(auto-fill, minmax(240px, 1fr))" }}>
        {ofertas.map((o) => (
          <div key={o.id} className="caixa" style={{ padding: 16, display: "grid", gap: 8, alignContent: "start" }}>
            <strong>{o.nome}</strong>
            {o.tipo === "HORARIO" ? (
              <>
                <span>{o.descontoPercentual?.toLocaleString("pt-BR")}% OFF {o.escopoNome ? `em ${o.escopoNome}` : "em toda a loja"}</span>
                <span className="suave">{quando(o)}{o.ativaAgora ? " · valendo agora" : ""}</span>
              </>
            ) : (
              <form action={adicionarCombo} style={{ display: "grid", gap: 8 }}>
                <input type="hidden" name="itens" value={o.itens.map((i) => `${i.varianteId}:${i.quantidade}`).join(",")} />
                <span className="suave">{o.itens.map((i) => `${i.quantidade}× ${i.nome}`).join(" + ")}</span>
                <span><span className="riscado">{moeda(o.precoNormal ?? 0)}</span> <strong>{moeda(o.precoCombo ?? 0)}</strong></span>
                <button type="submit" className="botao">Adicionar combo</button>
              </form>
            )}
          </div>
        ))}
      </div>
    </section>
  );
}
