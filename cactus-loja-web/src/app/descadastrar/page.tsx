import { redirect } from "next/navigation";
import { descadastrarLembretes } from "@/lib/acoes";

interface Props {
  searchParams: Promise<{ t?: string }>;
}

// no-referrer: o token do link não pode vazar para outros sites.
export const metadata = { title: "Não receber mais lembretes", robots: { index: false }, referrer: "no-referrer" as const };

export default async function DescadastrarPage({ searchParams }: Props) {
  const { t } = await searchParams;
  if (!t) redirect("/carrinho");

  return (
    <form action={descadastrarLembretes} className="detalhe">
      <h1>Não receber mais lembretes</h1>
      <p>Deixaremos de enviar lembretes de carrinho desta loja para o seu e-mail.</p>
      <input type="hidden" name="t" value={t} />
      <button type="submit">Confirmar</button>
    </form>
  );
}
