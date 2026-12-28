import { redirect } from "next/navigation";
import { recuperarCarrinho } from "@/lib/acoes";

interface Props {
  searchParams: Promise<{ t?: string }>;
}

// no-referrer: o token do link não pode vazar para outros sites.
export const metadata = { title: "Voltar ao meu carrinho", robots: { index: false }, referrer: "no-referrer" as const };

export default async function RecuperarCarrinhoPage({ searchParams }: Props) {
  const { t } = await searchParams;
  if (!t) redirect("/carrinho");

  return (
    <form action={recuperarCarrinho} className="detalhe">
      <h1>Voltar ao meu carrinho</h1>
      <p>Vamos separar de novo os itens que ainda houver em estoque.</p>
      <input type="hidden" name="t" value={t} />
      <button type="submit">Abrir carrinho</button>
    </form>
  );
}
