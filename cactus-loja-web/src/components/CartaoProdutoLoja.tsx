import { CartaoProdutoVista } from "@/components/CartaoProduto";
import { Produto, vitrine } from "@/lib/api";

/** Cartão de produto para Server Components: busca as parcelas sem juros da loja (cache de 30 s da vitrine). */
export async function CartaoProduto({ p, prioridade = false }: { p: Produto; prioridade?: boolean }) {
  const loja = await vitrine.loja().catch(() => null);
  return <CartaoProdutoVista p={p} prioridade={prioridade} parcelasSemJuros={loja?.parcelasSemJuros ?? 0} parcelaMinima={loja?.parcelaMinima ?? 0} />;
}
