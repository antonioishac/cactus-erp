import { NextResponse } from "next/server";
import type { Cotacao } from "@/lib/api";
import { ErroApi, carrinhoAtual, chamar, rascunho } from "@/lib/carrinho";
import { cupomNormalizado } from "@/lib/frete-cupom";
import { subdominio } from "@/lib/loja-do-host";

/**
 * Cotação de frete (POST /frete/cotacao da vitrine). Com `variante` (&qtd): cotação do produto; sem: itens do carrinho.
 * Devolve {opcoes, subtotal, freteGratisAcima, faltaParaFreteGratis}.
 */
export async function GET(req: Request) {
  const u = new URL(req.url).searchParams;
  const cep = (u.get("cep") ?? "").replace(/\D/g, "");
  const bairro = (u.get("bairro") ?? "").trim().slice(0, 80);
  const porBairro = u.get("porBairro") === "1" || bairro !== "";
  if (cep.length !== 8 && !porBairro) return NextResponse.json({ erro: "Informe um CEP com 8 dígitos." }, { status: 400 });

  let itens: { varianteId: number; quantidade: number }[];
  const variante = Number(u.get("variante"));
  if (variante > 0) {
    itens = [{ varianteId: variante, quantidade: Math.min(99, Math.max(1, Number(u.get("qtd")) || 1)) }];
  } else {
    const carrinho = await carrinhoAtual().catch(() => null);
    if (!carrinho || carrinho.itens.length === 0) return NextResponse.json({ erro: "Seu carrinho está vazio." }, { status: 409 });
    itens = carrinho.itens.map((i) => ({ varianteId: i.varianteProdutoLojaId, quantidade: i.quantidade }));
  }
  // Cupom: o do parâmetro (campo do checkout) ou o guardado no carrinho; a API só simula, não consome uso.
  const cupom = cupomNormalizado(u.get("cupom") ?? (await rascunho().catch(() => ({}) as Record<string, string>)).cupom);
  try {
    const r = await chamar<Cotacao>("POST", `/vitrine/${await subdominio()}/frete/cotacao`, { itens, ...(cep.length === 8 ? { cep } : {}), ...(bairro ? { bairro } : {}), ...(cupom ? { cupom } : {}) });
    return NextResponse.json(r, { headers: { "Cache-Control": "no-store" } });
  } catch (e) {
    if (e instanceof ErroApi) return NextResponse.json({ erro: e.message }, { status: 422 });
    return NextResponse.json({ erro: "Não foi possível calcular o frete agora." }, { status: 502 });
  }
}
