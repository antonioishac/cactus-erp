// Identidade da loja (white label). Fonte: GET /api/v1/vitrine/{sub}/tema. Enquanto o endpoint não existe (ou se cair),
// o tema é montado de /personalizacao + a loja.
import { cache } from "react";
import { Loja, Personalizacao, vitrine } from "@/lib/api";
import { origem } from "@/lib/loja-do-host";

export const FONTES = ["Inter", "Poppins", "Montserrat", "Playfair Display", "Lora", "Roboto", "Nunito", "DM Sans"] as const;
export type Fonte = (typeof FONTES)[number];
export type EstiloBotao = "quadrado" | "arredondado" | "pilula";
export type Densidade = "compacta" | "confortavel" | "espacosa";
export type EstiloCard = "sombra" | "borda" | "plano";
export type ModoTema = "claro" | "escuro" | "auto";

export const SECOES_HOME = ["banners", "beneficios", "categorias", "destaques", "promocoes", "marcas"] as const;
export type SecaoId = (typeof SECOES_HOME)[number];

export interface ItemMenu {
  rotulo: string;
  /** caminho interno ("/p/sobre") ou URL https */
  url: string;
}

export interface TemaLoja {
  logoClaro: string | null;
  logoEscuro: string | null;
  favicon: string | null;
  cores: { primaria: string | null; secundaria: string | null; destaque: string | null; fundo: string | null; texto: string | null; fundoEscuro: string | null; textoEscuro: string | null };
  densidade: Densidade;
  blocosConfianca: { icone: string; titulo: string; descricao: string | null }[];
  fonte: Fonte;
  /** px, 0–32 */
  raio: number;
  estiloBotao: EstiloBotao;
  estiloCard: EstiloCard;
  colunas: 3 | 4 | 5;
  modo: ModoTema;
  secoes: { id: SecaoId; ativa: boolean }[];
  paginas: { slug: string; titulo: string }[];
  menuCabecalho: ItemMenu[];
  menuRodape: ItemMenu[];
  dominio: string | null;
  seo: { titulo: string | null; descricao: string | null };
  /** G-XXXX / UA-... / GTM-XXXX */
  analyticsId: string | null;
  /** só dígitos */
  pixelId: string | null;
}

const ALIAS: Record<string, SecaoId> = { banners: "banners", hero: "banners", categorias: "categorias", destaques: "destaques", promocoes: "promocoes", ofertas: "promocoes", marcas: "marcas", beneficios: "beneficios", confianca: "beneficios" };
const HEX = /^#[0-9a-f]{6}$/i;
const cor = (v: unknown): string | null => (typeof v === "string" && HEX.test(v.trim()) ? v.trim() : null);
const texto = (v: unknown): string | null => (typeof v === "string" && v.trim() ? v.trim() : null);
const um = <T extends string>(v: unknown, validos: readonly T[], padrao: T): T => {
  const s = typeof v === "string" ? v.trim().toLowerCase() : "";
  return validos.find((x) => x.toLowerCase() === s) ?? padrao;
};
/** só caminho interno ou https: nada de javascript:/data: vindo de configuração do lojista */
const urlSegura = (v: unknown): string | null => {
  const s = texto(v);
  return s && (/^\/(?!\/)/.test(s) || /^https:\/\//i.test(s)) ? s : null;
};

/* eslint-disable @typescript-eslint/no-explicit-any */
function menu(v: unknown): ItemMenu[] {
  if (!Array.isArray(v)) return [];
  return v.flatMap((i: any): ItemMenu[] => {
    const r = texto(i?.rotulo ?? i?.titulo ?? i?.nome);
    const u = urlSegura(i?.url ?? i?.link);
    return r && u ? [{ rotulo: r, url: u }] : [];
  });
}

export const TEMA_PADRAO: TemaLoja = {
  logoClaro: null, logoEscuro: null, favicon: null,
  cores: { primaria: null, secundaria: null, destaque: null, fundo: null, texto: null, fundoEscuro: null, textoEscuro: null },
  densidade: "confortavel", blocosConfianca: [],
  fonte: "Inter", raio: 14, estiloBotao: "arredondado", estiloCard: "sombra", colunas: 4, modo: "auto",
  secoes: SECOES_HOME.map((id) => ({ id, ativa: true })),
  paginas: [], menuCabecalho: [], menuRodape: [], dominio: null,
  seo: { titulo: null, descricao: null }, analyticsId: null, pixelId: null,
};

/** Aceita o contrato do backend com tolerância (chaves em português, planas ou agrupadas) e devolve o tema validado. */
export function normalizarTema(raw: any, base: TemaLoja = TEMA_PADRAO): TemaLoja {
  if (!raw || typeof raw !== "object") return base;
  // contrato do backend agrupa fonte/raio/estilos/colunas em `estilo`: achata para a leitura abaixo
  if (raw.estilo && typeof raw.estilo === "object") raw = { ...raw.estilo, ...raw };
  const c = raw.cores ?? {};
  const colunas = Number(raw.colunasGrade ?? raw.colunas ?? base.colunas);
  let secoes = base.secoes;
  const bruta = raw.secoes ?? raw.secoesHome ?? raw.homeSecoes;
  const lista = typeof bruta === "string" ? bruta.split(",").map((x) => x.trim()).filter(Boolean) : bruta;
  if (Array.isArray(lista) && lista.length > 0) {
    const vistas = new Set<SecaoId>();
    const dadas = [...lista]
      .sort((a: any, b: any) => (Number(a?.ordem) || 0) - (Number(b?.ordem) || 0))
      .flatMap((s: any) => {
        const id = ALIAS[(typeof s === "string" ? s : String(s?.secao ?? s?.id ?? s?.tipo ?? s?.chave ?? "")).toLowerCase()] ?? ("" as SecaoId);
        if (!SECOES_HOME.includes(id) || vistas.has(id)) return [];
        vistas.add(id);
        return [{ id, ativa: typeof s === "string" ? true : s?.ativa !== false && s?.ativo !== false }];
      });
    // seção que o backend não mencionou fica fora: quem configura a ordem decide o que aparece
    secoes = dadas;
  }
  const slugOk = (s: unknown) => (typeof s === "string" && /^[a-z0-9][a-z0-9-]{0,79}$/.test(s) ? s : null);
  const paginas = Array.isArray(raw.paginas)
    ? raw.paginas.flatMap((p: any) => {
        const slug = slugOk(p?.slug);
        const titulo = texto(p?.titulo);
        return slug && titulo && p?.ativa !== false && p?.publicada !== false ? [{ slug, titulo }] : [];
      })
    : base.paginas;
  const analytics = texto(raw.analyticsId ?? raw.gaId ?? raw.googleAnalyticsId ?? raw.seo?.googleAnalyticsId);
  const pixel = texto(raw.pixelId ?? raw.facebookPixelId ?? raw.metaPixelId ?? raw.seo?.facebookPixelId);
  const itens: any[] = Array.isArray(raw.menus) ? raw.menus : [];
  const dePos = (p: string) => (itens.length ? itens.filter((i) => String(i?.posicao ?? i?.area ?? "").toUpperCase() === p).sort((a, b) => (a?.ordem ?? 0) - (b?.ordem ?? 0)) : undefined);
  const menuCab = raw.menuCabecalho ?? raw.menus?.cabecalho ?? dePos("CABECALHO");
  const menuRod = raw.menuRodape ?? raw.menus?.rodape ?? dePos("RODAPE");
  return {
    logoClaro: texto(raw.logoClaro ?? raw.logo) ?? base.logoClaro,
    logoEscuro: texto(raw.logoEscuroUrl ?? raw.logoEscuro) ?? base.logoEscuro,
    favicon: texto(raw.faviconUrl ?? raw.favicon) ?? base.favicon,
    cores: {
      primaria: cor(c.primaria ?? raw.corPrimaria) ?? base.cores.primaria,
      secundaria: cor(c.secundaria ?? raw.corSecundaria) ?? base.cores.secundaria,
      destaque: cor(c.destaque ?? raw.corDestaque) ?? base.cores.destaque,
      fundo: cor(c.fundo ?? raw.corFundo) ?? base.cores.fundo,
      texto: cor(c.texto ?? raw.corTexto) ?? base.cores.texto,
      fundoEscuro: cor(c.fundoEscuro ?? raw.corFundoEscuro) ?? base.cores.fundoEscuro,
      textoEscuro: cor(c.textoEscuro ?? raw.corTextoEscuro) ?? base.cores.textoEscuro,
    },
    fonte: FONTES.find((f) => f.toLowerCase() === String(raw.fonte ?? raw.fontePrincipal ?? "").toLowerCase()) ?? base.fonte,
    raio: Number.isFinite(Number(raw.raioBorda ?? raw.raio)) ? Math.min(32, Math.max(0, Math.round(Number(raw.raioBorda ?? raw.raio)))) : base.raio,
    densidade: um(raw.densidade, ["compacta", "confortavel", "espacosa"], base.densidade),
    blocosConfianca: Array.isArray(raw.blocosConfianca)
      ? raw.blocosConfianca.flatMap((b: any) => (texto(b?.titulo) ? [{ icone: texto(b?.icone) ?? "", titulo: texto(b.titulo)!, descricao: texto(b?.descricao) }] : []))
      : base.blocosConfianca,
    estiloBotao: um(raw.estiloBotao, ["quadrado", "arredondado", "pilula"], base.estiloBotao),
    estiloCard: um(raw.estiloCard, ["sombra", "borda", "plano"], base.estiloCard),
    colunas: colunas === 3 || colunas === 5 ? colunas : colunas === 4 ? 4 : base.colunas,
    modo: um(String(raw.modoTema ?? raw.modo ?? "").replace(/^automatico$/i, "auto"), ["claro", "escuro", "auto"], base.modo),
    secoes,
    paginas,
    menuCabecalho: menuCab ? menu(menuCab) : base.menuCabecalho,
    menuRodape: menuRod ? menu(menuRod) : base.menuRodape,
    dominio: texto(raw.dominio ?? raw.dominioProprio) ?? base.dominio,
    seo: { titulo: texto(raw.seo?.titulo ?? raw.seoTitulo) ?? base.seo.titulo, descricao: texto(raw.seo?.descricao ?? raw.seoDescricao) ?? base.seo.descricao },
    // ids vão para <script>: só formatos conhecidos, nunca texto livre
    analyticsId: analytics && /^(G|UA|GTM|AW)-[A-Z0-9-]{3,20}$/i.test(analytics) ? analytics.toUpperCase() : null,
    pixelId: pixel && /^\d{6,20}$/.test(pixel) ? pixel : null,
  };
}

function dePersonalizacao(loja: Loja | null, p: Personalizacao | null): TemaLoja {
  return normalizarTema({ corPrimaria: p?.corPrimaria ?? loja?.corPrimaria, corSecundaria: p?.corSecundaria, corDestaque: p?.corDestaque });
}

/** Tema da loja desta requisição (uma busca por render, mesmo chamado em vários componentes). */
export const temaLoja = cache(async (): Promise<TemaLoja> => {
  try {
    return normalizarTema(await vitrine.tema());
  } catch {
    // endpoint ainda inexistente (404) ou API fora do ar: monta pelo que já existe
    const [loja, pers] = await Promise.all([vitrine.loja().catch(() => null), vitrine.personalizacao().catch(() => null)]);
    const base = dePersonalizacao(loja, pers);
    return base;
  }
});

const HOST_OK = /^[a-z0-9]([a-z0-9.-]*[a-z0-9])?$/i;

/** Endereço público do site para URLs absolutas (canonical, sitemap, robots): o domínio próprio da loja (vindo da API) quando
 *  houver; senão o host desta requisição. O domínio próprio é o endereço canônico mesmo se a visita veio pelo subdomínio. */
export async function origemPublica(): Promise<string> {
  const atual = await origem();
  try {
    const d = (await temaLoja()).dominio?.toLowerCase();
    if (d && HOST_OK.test(d) && !/^[\d.]+$/.test(d)) return `https://${d}`;
  } catch {
    // sem tema: usa o host da requisição
  }
  return atual;
}
