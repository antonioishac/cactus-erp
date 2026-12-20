import Link from "next/link";
import type { Categoria, Loja, Personalizacao } from "@/lib/api";
import type { TemaLoja } from "@/lib/tema-loja";
import { LinkMenu } from "@/components/Cabecalho";

const url = (v: string, base: string) => (/^https?:\/\//i.test(v) ? v : `${base}${v.replace(/^@/, "")}`);

export function Rodape({ loja, categorias, pers, tema }: { loja: Loja; categorias: Categoria[]; pers: Personalizacao | null; tema: TemaLoja }) {
  const raiz = categorias.filter((c) => c.categoriaPaiId === null).slice(0, 6);
  return (
    <footer className="rodape">
      <div className="miolo">
        <div>
          <h4>{loja.nome}</h4>
          <p className="suave" style={{ maxWidth: "38ch", whiteSpace: "pre-line" }}>
            {pers?.sobre ?? pers?.slogan ?? "Compre com tranquilidade: pagamento protegido, entrega acompanhada e atendimento de gente de verdade."}
          </p>
          {(pers?.whatsapp || pers?.instagram || pers?.facebook) && (
            <ul className="redes" style={{ marginTop: 14, display: "flex", gap: 14, flexWrap: "wrap" }}>
              {pers?.whatsapp && <li><a href={`https://wa.me/${pers.whatsapp.replace(/\D/g, "")}`} target="_blank" rel="noreferrer">WhatsApp</a></li>}
              {pers?.instagram && <li><a href={url(pers.instagram, "https://instagram.com/")} target="_blank" rel="noreferrer">Instagram</a></li>}
              {pers?.facebook && <li><a href={url(pers.facebook, "https://facebook.com/")} target="_blank" rel="noreferrer">Facebook</a></li>}
            </ul>
          )}
          <div className="pagamentos" style={{ marginTop: 16 }} aria-label="Formas de pagamento">
            <span>PIX</span><span>Boleto</span><span>Cartão</span>
          </div>
        </div>
        <div>
          <h4>Categorias</h4>
          <ul>
            {raiz.map((c) => (
              <li key={c.id}><Link href={`/produtos?categoria=${c.id}`}>{c.nome}</Link></li>
            ))}
            <li><Link href="/produtos?promocao=1">Ofertas</Link></li>
          </ul>
          {(tema.paginas.length > 0 || tema.menuRodape.length > 0) && (
            <>
              <h4 style={{ marginTop: 20 }}>Institucional</h4>
              <ul>
                {tema.paginas.map((p) => <li key={p.slug}><Link href={`/p/${p.slug}`}>{p.titulo}</Link></li>)}
                {tema.menuRodape.filter((m) => !tema.paginas.some((p) => m.url === `/p/${p.slug}`)).map((m) => <li key={m.rotulo + m.url}><LinkMenu item={m} /></li>)}
              </ul>
            </>
          )}
        </div>
        <div>
          <h4>Minha conta</h4>
          <ul>
            <li><Link href="/meus-pedidos">Meus pedidos</Link></li>
            <li><Link href="/pedido">Acompanhar entrega</Link></li>
            <li><Link href="/favoritos">Favoritos</Link></li>
            <li><Link href="/carrinho">Carrinho</Link></li>
          </ul>
        </div>
        <div>
          <h4>Atendimento</h4>
          <ul>
            {loja.emailContato && <li><a href={`mailto:${loja.emailContato}`}>{loja.emailContato}</a></li>}
            {loja.telefone && <li><a href={`tel:${loja.telefone.replace(/\D/g, "")}`}>{formataTelefone(loja.telefone)}</a></li>}
            <li className="suave">Seg a sex, das 9h às 18h</li>
            <li className="suave">Troca em até 7 dias após o recebimento</li>
          </ul>
        </div>
        <div className="fim">
          <span>© {new Date().getFullYear()} {loja.nome}. Todos os direitos reservados.</span>
          <span>{pers?.textoRodape ?? "Preços e estoque sujeitos a alteração sem aviso prévio."}</span>
        </div>
      </div>
    </footer>
  );
}

function formataTelefone(t: string) {
  const d = t.replace(/\D/g, "");
  if (d.length === 11) return `(${d.slice(0, 2)}) ${d.slice(2, 7)}-${d.slice(7)}`;
  if (d.length === 10) return `(${d.slice(0, 2)}) ${d.slice(2, 6)}-${d.slice(6)}`;
  return t;
}
