"use client";
import { useRouter } from "next/navigation";
import { useEffect, useId, useRef, useState } from "react";
import { IcBusca } from "@/components/Icones";

interface Sugestao {
  id: number;
  nome: string;
  marca: string | null;
  categoria: string;
  preco: string | null;
  imagem: number | null;
}
interface Atalhos {
  categorias: { id: number; nome: string }[];
  marcas: string[];
}

/** Barra de busca com autocomplete e atalho Ctrl/⌘+K. Sem JavaScript, é um formulário GET para /produtos. */
export function BuscaTopo({ inicial = "" }: { inicial?: string }) {
  const router = useRouter();
  const idLista = useId();
  const campo = useRef<HTMLInputElement>(null);
  const [texto, setTexto] = useState(inicial);
  const [itens, setItens] = useState<Sugestao[]>([]);
  const [atalhos, setAtalhos] = useState<Atalhos>({ categorias: [], marcas: [] });
  const [aberto, setAberto] = useState(false);
  const [ativo, setAtivo] = useState(-1);
  const [atalho, setAtalho] = useState("Ctrl K");

  useEffect(() => {
    setAtalho(/Mac|iPhone|iPad/.test(navigator.platform) ? "⌘ K" : "Ctrl K");
    const tecla = (e: KeyboardEvent) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "k") {
        e.preventDefault();
        campo.current?.focus();
        campo.current?.select();
      }
    };
    window.addEventListener("keydown", tecla);
    return () => window.removeEventListener("keydown", tecla);
  }, []);

  useEffect(() => {
    const q = texto.trim();
    if (q.length < 2) {
      setItens([]);
      setAtalhos({ categorias: [], marcas: [] });
      return;
    }
    const controle = new AbortController();
    const espera = setTimeout(async () => {
      try {
        const r = await fetch(`/api/sugestoes?q=${encodeURIComponent(q)}`, { signal: controle.signal });
        if (r.ok) {
          const d = await r.json();
          setItens(d.produtos ?? []);
          setAtalhos({ categorias: d.categorias ?? [], marcas: d.marcas ?? [] });
        }
      } catch {
        // cancelada ou rede fora: mantém a lista anterior
      }
    }, 180);
    return () => {
      clearTimeout(espera);
      controle.abort();
    };
  }, [texto]);

  function enviar(e: React.FormEvent) {
    const escolhido = ativo >= 0 ? itens[ativo] : null;
    if (escolhido) {
      e.preventDefault();
      setAberto(false);
      router.push(`/produtos/${escolhido.id}`);
    }
  }

  function teclado(e: React.KeyboardEvent) {
    if (e.key === "ArrowDown" && itens.length) {
      e.preventDefault();
      setAberto(true);
      setAtivo((a) => (a + 1) % itens.length);
    } else if (e.key === "ArrowUp" && itens.length) {
      e.preventDefault();
      setAtivo((a) => (a <= 0 ? itens.length - 1 : a - 1));
    } else if (e.key === "Escape") {
      setAberto(false);
      setAtivo(-1);
    }
  }

  const mostrar = aberto && texto.trim().length >= 2;

  return (
    <div
      className="busca-wrap"
      onBlur={(e) => {
        if (!e.currentTarget.contains(e.relatedTarget)) setAberto(false);
      }}
    >
      <form action="/produtos" role="search" className="busca" onSubmit={enviar}>
        <IcBusca />
        <input
          ref={campo}
          name="busca"
          type="search"
          value={texto}
          placeholder="Buscar produtos, marcas e categorias"
          aria-label="Buscar produtos"
          role="combobox"
          aria-expanded={mostrar}
          aria-controls={idLista}
          aria-autocomplete="list"
          aria-activedescendant={ativo >= 0 ? `${idLista}-${ativo}` : undefined}
          autoComplete="off"
          onChange={(e) => {
            setTexto(e.target.value);
            setAberto(true);
            setAtivo(-1);
          }}
          onFocus={() => setAberto(true)}
          onKeyDown={teclado}
        />
        <kbd aria-hidden="true">{atalho}</kbd>
        <button type="submit">Buscar</button>
      </form>
      {mostrar && (
        <div className="sugestoes">
          {atalhos.categorias.length + atalhos.marcas.length > 0 && (
            <div className="atalhos-busca">
              {atalhos.categorias.map((c) => (
                <a key={`c${c.id}`} href={`/produtos?categoria=${c.id}`} onClick={() => setAberto(false)}>em {c.nome}</a>
              ))}
              {atalhos.marcas.map((m) => (
                <a key={`m${m}`} href={`/produtos?marca=${encodeURIComponent(m)}`} onClick={() => setAberto(false)}>{m}</a>
              ))}
            </div>
          )}
          {itens.length === 0 ? (
            <p className="suave" style={{ padding: "14px 12px" }}>Nada encontrado para “{texto.trim()}”. Tente outra palavra.</p>
          ) : (
            <>
              <p className="rotulo">Produtos</p>
              <ul id={idLista} role="listbox" aria-label="Sugestões">
                {itens.map((s, i) => (
                  <li key={s.id} id={`${idLista}-${i}`} role="option" aria-selected={i === ativo}>
                    <a href={`/produtos/${s.id}`} onClick={() => setAberto(false)}>
                      {s.imagem ? (
                        <img className="mini" src={`/imagens/${s.imagem}`} alt="" width={44} height={44} />
                      ) : (
                        <span className="mini" />
                      )}
                      <span style={{ flex: 1, minWidth: 0 }}>
                        <strong style={{ display: "block", fontSize: ".92rem", overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" }}>{s.nome}</strong>
                        <span className="suave">{[s.marca, s.categoria].filter(Boolean).join(" · ")}</span>
                      </span>
                      {s.preco && <strong style={{ fontSize: ".92rem" }}>{s.preco}</strong>}
                    </a>
                  </li>
                ))}
              </ul>
            </>
          )}
        </div>
      )}
    </div>
  );
}
