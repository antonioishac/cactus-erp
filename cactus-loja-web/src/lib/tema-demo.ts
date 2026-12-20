// TEMPORÁRIO: temas de demonstração (LOJA_TEMA_DEMO=1) para validar o white label enquanto o endpoint /tema do backend
// não está no ar. Com o endpoint nada aqui é usado; remover junto com a flag.
export const TEMAS_DEMO: Record<string, unknown> = {
  "cactus-tech": {
    corPrimaria: "#0d9488", fonte: "Inter", raioBorda: 8, estiloBotao: "ARREDONDADO", estiloCard: "BORDA", colunasGrade: 4, densidade: "COMPACTA",
    homeSecoes: "BANNERS,CATEGORIAS,PROMOCOES,DESTAQUES,MARCAS",
    paginas: [{ slug: "sobre", titulo: "Sobre a Cactus Tech" }, { slug: "trocas", titulo: "Trocas e devoluções" }],
    menus: [{ posicao: "CABECALHO", rotulo: "Lançamentos", url: "/produtos?ordem=LANCAMENTOS" }, { posicao: "CABECALHO", rotulo: "Sobre", url: "/p/sobre" }],
  },
  "boutique-maria": {
    corPrimaria: "#9f1239", corSecundaria: "#0E3B2B", corDestaque: "#F59E0B", fonte: "Playfair Display", raioBorda: 0, estiloBotao: "QUADRADO", estiloCard: "PLANO", colunasGrade: 3, densidade: "ESPACOSA",
    homeSecoes: "BANNERS,DESTAQUES,CATEGORIAS,PROMOCOES",
    paginas: [{ slug: "sobre", titulo: "Nossa história" }, { slug: "guia-de-tamanhos", titulo: "Guia de tamanhos" }],
  },
  "mercadinho-cactus": {
    corPrimaria: "#16a34a", corSecundaria: "#14532d", corDestaque: "#f97316", fonte: "Nunito", raioBorda: 20, estiloBotao: "PILULA", estiloCard: "SOMBRA", colunasGrade: 5, modoTema: "AUTOMATICO",
    homeSecoes: "PROMOCOES,BANNERS,CATEGORIAS,BENEFICIOS,DESTAQUES",
    paginas: [{ slug: "entrega", titulo: "Como entregamos" }],
    blocosConfianca: [{ icone: "caminhao", titulo: "Entrega no mesmo dia", descricao: "Pedidos até 14h" }, { icone: "cartao", titulo: "Pix com 5% off", descricao: null }],
  },
};
