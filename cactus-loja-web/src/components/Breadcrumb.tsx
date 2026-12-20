import Link from "next/link";

export function Breadcrumb({ trilha }: { trilha: { nome: string; href?: string }[] }) {
  return (
    <nav className="breadcrumb" aria-label="Você está em">
      <ol>
        <li><Link href="/">Início</Link></li>
        {trilha.map((t, i) => (
          <li key={i}>{t.href && i < trilha.length - 1 ? <Link href={t.href}>{t.nome}</Link> : <span aria-current="page">{t.nome}</span>}</li>
        ))}
      </ol>
    </nav>
  );
}
