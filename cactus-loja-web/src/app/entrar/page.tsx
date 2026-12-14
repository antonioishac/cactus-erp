import { entrar, pedirAcesso } from "@/lib/acoes";

interface Props {
  searchParams: Promise<{ token?: string }>;
}

// no-referrer: o token do link não pode vazar para outros sites.
export const metadata = { title: "Entrar", robots: { index: false }, referrer: "no-referrer" as const };

export default async function EntrarPage({ searchParams }: Props) {
  const { token } = await searchParams;

  if (token) {
    return (
      <form action={entrar} className="detalhe">
        <h1>Acessar meus pedidos</h1>
        <input type="hidden" name="token" value={token} />
        <button type="submit">Entrar</button>
      </form>
    );
  }

  return (
    <div className="detalhe">
      <h1>Meus pedidos</h1>
      <p>Informe o e-mail usado na compra. Enviaremos um link de acesso, sem senha.</p>
      <form action={pedirAcesso} className="linha">
        <input name="email" type="email" required maxLength={120} autoComplete="email" aria-label="E-mail" />
        <button type="submit">Enviar link</button>
      </form>
    </div>
  );
}
