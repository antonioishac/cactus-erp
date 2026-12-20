"use client";
import { useEffect, useMemo, useState } from "react";
import { adicionar } from "@/lib/acoes";
import type { Variante } from "@/lib/api";
import { corHex, ehCor, moeda, textoParcelas } from "@/lib/produto-util";
import { FavoritoBotao } from "@/components/FavoritoBotao";
import { FreteCep } from "@/components/FreteCep";
import { IcCarrinho } from "@/components/Icones";

/** Seleção de variantes (cor/tamanho…) com preço e disponibilidade ao vivo, quantidade e botões de compra. */
export function CompraProduto({ produtoId, nome, variantes, parcelasSemJuros = 0, parcelaMinima = 0 }: { produtoId: number; nome: string; variantes: Variante[]; parcelasSemJuros?: number; parcelaMinima?: number }) {
  // grupos de atributo, na ordem em que aparecem
  const grupos = useMemo(() => {
    const m = new Map<string, string[]>();
    for (const v of variantes) for (const a of v.atributos) {
      const l = m.get(a.atributoCategoriaNome) ?? [];
      if (!l.includes(a.valor)) l.push(a.valor);
      m.set(a.atributoCategoriaNome, l);
    }
    return [...m.entries()];
  }, [variantes]);

  const inicial = variantes.find((v) => v.disponivel) ?? variantes[0];
  const [sel, setSel] = useState<Record<string, string>>(() => Object.fromEntries((inicial?.atributos ?? []).map((a) => [a.atributoCategoriaNome, a.valor])));
  const [qtd, setQtd] = useState(1);

  const casa = (v: Variante, s: Record<string, string>) => Object.entries(s).every(([k, val]) => v.atributos.some((a) => a.atributoCategoriaNome === k && a.valor === val));
  const atual = variantes.find((v) => casa(v, sel)) ?? (grupos.length === 0 ? variantes[0] : undefined);

  // uma opção fica desabilitada se, com as outras escolhas, nenhuma variante disponível existir
  const possivel = (grupo: string, valor: string) => variantes.some((v) => v.disponivel && casa(v, { ...sel, [grupo]: valor }));
  const escolher = (grupo: string, valor: string) => {
    let proximo = { ...sel, [grupo]: valor };
    if (!variantes.some((v) => casa(v, proximo) && v.disponivel)) {
      // troca as outras escolhas para a primeira variante disponível com o valor tocado
      const alvo = variantes.find((v) => v.disponivel && casa(v, { [grupo]: valor }));
      if (alvo) proximo = Object.fromEntries(alvo.atributos.map((a) => [a.atributoCategoriaNome, a.valor]));
    }
    setSel(proximo);
  };

  const disponivel = !!atual?.disponivel;
  const precoAtual = atual ? (atual.precoPromocional ?? atual.precoVenda) : null;
  const de = atual && atual.precoPromocional !== null && atual.precoVenda > atual.precoPromocional ? atual.precoVenda : null;
  const desconto = de && precoAtual ? Math.round((1 - precoAtual / de) * 100) : 0;
  const faixa = !atual ? variantes.filter((v) => v.disponivel).map((v) => v.precoPromocional ?? v.precoVenda) : [];

  useEffect(() => {
    document.body.classList.add("tem-compra-fixa");
    return () => document.body.classList.remove("tem-compra-fixa");
  }, []);

  return (
    <div className="caixa-compra">
    <form action={adicionar} id="compra" className="form-compra">
      <input type="hidden" name="produtoId" value={produtoId} />
      <input type="hidden" name="varianteId" value={atual?.id ?? ""} />
      <input type="hidden" name="quantidade" value={qtd} />

      <div className="preco-bloco" aria-live="polite">
        {de && <span className="de">{moeda(de)}</span>}
        <span className="por">
          {precoAtual !== null ? moeda(precoAtual) : faixa.length ? `a partir de ${moeda(Math.min(...faixa))}` : "Indisponível"}
          {desconto > 0 && <span className="selo promo" style={{ marginLeft: 10, verticalAlign: "middle" }}>-{desconto}%</span>}
        </span>
        {precoAtual !== null && disponivel && textoParcelas(precoAtual, parcelasSemJuros, parcelaMinima) && <span className="parcela">ou {textoParcelas(precoAtual, parcelasSemJuros, parcelaMinima)} no cartão</span>}
      </div>

      {grupos.map(([grupo, valores]) => (
        <fieldset key={grupo} className="opcoes-grupo" style={{ border: 0, padding: 0, margin: 0, minWidth: 0 }}>
          <legend className="rot">{grupo}: <span>{sel[grupo] ?? "escolha"}</span></legend>
          <div className="pilulas">
            {valores.map((valor) => {
              const hex = ehCor(grupo) ? corHex(valor) : null;
              return (
                <label key={valor} className="pilula">
                  <input type="radio" name={`opt-${grupo}`} value={valor} checked={sel[grupo] === valor} disabled={!possivel(grupo, valor) && sel[grupo] !== valor} onChange={() => escolher(grupo, valor)} />
                  <span>{hex && <i className="bola" style={{ background: hex }} />}{valor}</span>
                </label>
              );
            })}
          </div>
        </fieldset>
      ))}

      {grupos.length > 1 && !atual && <p className="esgotado" role="alert">Esta combinação não existe. Escolha outra opção.</p>}
      {atual && <p className={`estoque ${disponivel ? "ok" : "zero"}`}>{disponivel ? "● Em estoque, pronta entrega" : "● Indisponível no momento"}</p>}

      {disponivel ? (
        <div className="compra-acoes">
          <div className="stepper" role="group" aria-label="Quantidade">
            <button type="button" aria-label="Diminuir quantidade" onClick={() => setQtd((q) => Math.max(1, q - 1))}>−</button>
            <input value={qtd} inputMode="numeric" aria-label="Quantidade" onChange={(e) => setQtd(Math.min(99, Math.max(1, Number(e.target.value.replace(/\D/g, "")) || 1)))} />
            <button type="button" aria-label="Aumentar quantidade" onClick={() => setQtd((q) => Math.min(99, q + 1))}>+</button>
          </div>
          <button type="submit" name="destino" value="mini" className="botao contorno grande"><IcCarrinho width={20} height={20} /> Adicionar ao carrinho</button>
          <button type="submit" name="destino" value="checkout" className="botao grande comprar">Comprar agora</button>
        </div>
      ) : (
        <p className="suave">Escolha outra opção ou volte mais tarde. Você pode favoritar para encontrá-lo depois.</p>
      )}
      <FavoritoBotao id={produtoId} nome={nome} rotulo />

      {disponivel && precoAtual !== null && (
        <div className="compra-fixa">
          <div style={{ lineHeight: 1.2 }}>
            <strong style={{ fontSize: "1.15rem" }}>{moeda(precoAtual)}</strong>
            {textoParcelas(precoAtual, parcelasSemJuros, parcelaMinima) && <div className="suave" style={{ fontSize: ".78rem" }}>{textoParcelas(precoAtual, parcelasSemJuros, parcelaMinima)}</div>}
          </div>
          <button type="submit" name="destino" value="mini" className="botao grande">Adicionar</button>
        </div>
      )}
    </form>
    {atual && disponivel && <FreteCep base="/api/frete?cep=" extra={`&variante=${atual.id}&qtd=${qtd}`} />}
    </div>
  );
}
