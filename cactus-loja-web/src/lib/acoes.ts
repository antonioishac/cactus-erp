"use server";

import { headers } from "next/headers";
import { redirect } from "next/navigation";
import { vitrine } from "@/lib/api";
import { subdominio } from "@/lib/loja-do-host";
import {
  COOKIE_AVISO,
  COOKIE_CARRINHO,
  COOKIE_CONTA,
  COOKIE_PEDIDO,
  COOKIE_RASCUNHO,
  Carrinho,
  ErroApi,
  apagarCookie,
  carrinhoAtual,
  chamar,
  gravarCookie,
  lerCookie,
} from "@/lib/carrinho";

const DIAS = 86_400;

const texto = (form: FormData, nome: string) => String(form.get(nome) ?? "").trim();
const opcional = (form: FormData, nome: string) => texto(form, nome) || null;
const digitos = (form: FormData, nome: string) => texto(form, nome).replace(/\D/g, "") || null;

/** Guarda a mensagem num cookie curto (não na URL, para ninguém forjar aviso por link) e volta à página. */
async function avisar(mensagem: string, destino: string): Promise<never> {
  await gravarCookie(COOKIE_AVISO, mensagem, 15);
  redirect(destino);
}

async function tentar(destino: string, acao: () => Promise<void>) {
  // Uma nova ação descarta o aviso anterior, para ele não aparecer na tela de sucesso.
  await apagarCookie(COOKIE_AVISO);
  try {
    await acao();
  } catch (e) {
    if (e instanceof ErroApi) await avisar(e.message, destino);
    throw e;
  }
}

/** Caminho interno seguro para voltar (nunca um endereço externo). */
function caminhoSeguro(valor: string, padrao: string) {
  return /^\/(?!\/)[\w\-/?=&%.,:]*$/.test(valor) ? valor : padrao;
}

/** Página de onde veio o envio (cabeçalho Referer), sem o "mini" de uma abertura anterior. */
async function paginaDeOrigem(padrao: string) {
  try {
    const ref = (await headers()).get("referer");
    if (!ref) return padrao;
    const u = new URL(ref);
    u.searchParams.delete("mini");
    return caminhoSeguro(u.pathname + u.search, padrao);
  } catch {
    return padrao;
  }
}

const comMini = (caminho: string) => caminho + (caminho.includes("?") ? "&" : "?") + "mini=1";

export async function adicionar(form: FormData) {
  const varianteId = Number(texto(form, "varianteId"));
  const produtoId = Number(texto(form, "produtoId"));
  const quantidade = Math.max(1, Math.trunc(Number(texto(form, "quantidade")) || 1));
  const destino = texto(form, "destino");
  const opcoes = form.getAll("opcao").map(Number).filter((id) => id > 0);
  const observacao = texto(form, "observacao").slice(0, 200);
  const personalizado = opcoes.length > 0 || !!observacao;
  await tentar(`/produtos/${produtoId}`, async () => {
    let carrinho = await carrinhoAtual();
    if (!carrinho) {
      const loja = await vitrine.loja();
      carrinho = await chamar<Carrinho>("POST", "/carrinhos", { lojaId: loja.id });
      await gravarCookie(COOKIE_CARRINHO, carrinho.token, 7 * DIAS);
    }
    const base = `/carrinhos/${carrinho.token}/itens`;
    // item com opções ou observação é sempre uma linha nova; só itens simples somam quantidade
    const existente = personalizado ? undefined : carrinho.itens?.find((i) => i.varianteProdutoLojaId === varianteId && !i.opcoes?.length && !i.observacao);
    if (existente) {
      await chamar("PUT", `${base}/${existente.id}`, { quantidade: existente.quantidade + quantidade });
    } else {
      await chamar("POST", base, { varianteProdutoLojaId: varianteId, quantidade, ...(opcoes.length ? { opcoes } : {}), ...(observacao ? { observacao } : {}) });
    }
  });
  if (destino === "checkout") redirect("/checkout");
  if (destino === "mini") redirect(comMini(await paginaDeOrigem(`/produtos/${produtoId}`)));
  redirect("/carrinho");
}

/** Coloca os itens do combo no carrinho; o preço fechado é calculado pela API. */
export async function adicionarCombo(form: FormData) {
  const itens = texto(form, "itens").split(",").map((i) => i.split(":").map(Number));
  await tentar("/", async () => {
    let carrinho = await carrinhoAtual();
    if (!carrinho) {
      const loja = await vitrine.loja();
      carrinho = await chamar<Carrinho>("POST", "/carrinhos", { lojaId: loja.id });
      await gravarCookie(COOKIE_CARRINHO, carrinho.token, 7 * DIAS);
    }
    const base = `/carrinhos/${carrinho.token}/itens`;
    for (const [varianteId, quantidade] of itens) {
      const existente = carrinho.itens?.find((i) => i.varianteProdutoLojaId === varianteId && !i.opcoes?.length && !i.observacao);
      if (existente) await chamar("PUT", `${base}/${existente.id}`, { quantidade: existente.quantidade + quantidade });
      else await chamar("POST", base, { varianteProdutoLojaId: varianteId, quantidade });
    }
  });
  redirect("/carrinho");
}

export async function alterarItem(form: FormData) {
  const itemId = Number(texto(form, "itemId"));
  const quantidade = Math.trunc(Number(texto(form, "quantidade")) || 0);
  const volta = texto(form, "volta") === "origem" ? await paginaDeOrigem("/carrinho") : "/carrinho";
  await tentar(volta, async () => {
    const carrinho = await carrinhoAtual();
    if (!carrinho) return;
    const caminho = `/carrinhos/${carrinho.token}/itens/${itemId}`;
    if (quantidade > 0) await chamar("PUT", caminho, { quantidade });
    else await chamar("DELETE", caminho);
  });
  redirect(volta === "/carrinho" ? volta : comMini(volta));
}

/** Guarda o cupom digitado no carrinho; a API o valida ao finalizar (o rascunho é lido pelo checkout). */
export async function guardarCupom(form: FormData) {
  const cupom = texto(form, "cupom").slice(0, 30).toUpperCase();
  let atual: Record<string, string> = {};
  try {
    atual = JSON.parse((await lerCookie(COOKIE_RASCUNHO)) ?? "{}");
  } catch {
    // rascunho inválido
  }
  await gravarCookie(COOKIE_RASCUNHO, JSON.stringify({ ...atual, cupom }), 600);
  await avisar(cupom ? `Cupom ${cupom} guardado: ele será conferido ao confirmar o pedido.` : "Cupom removido.", "/carrinho");
}

/** Link do e-mail de carrinho abandonado: só o POST reabre, para que verificadores de e-mail não o acionem. */
export async function recuperarCarrinho(form: FormData) {
  await tentar("/carrinho", async () => {
    const carrinho = await chamar<Carrinho>("POST", "/carrinhos/lembretes/recuperar", { token: texto(form, "t") });
    await gravarCookie(COOKIE_CARRINHO, carrinho.token, 30 * DIAS);
  });
  redirect("/carrinho");
}

export async function descadastrarLembretes(form: FormData) {
  await tentar("/carrinho", async () => {
    await chamar("POST", "/carrinhos/lembretes/descadastro", { token: texto(form, "t") });
  });
  await avisar("Pronto: você não receberá mais lembretes de carrinho desta loja.", "/carrinho");
}

export async function salvarContato(form: FormData) {
  await tentar("/carrinho", async () => {
    const carrinho = await carrinhoAtual();
    if (carrinho) await chamar("PUT", `/carrinhos/${carrinho.token}/contato`, { email: texto(form, "email") });
  });
  await avisar("Pronto! Vamos lembrar você deste carrinho.", "/carrinho");
}

const CAMPOS_CHECKOUT = ["nome", "email", "cpf", "telefone", "logradouro", "numero", "complemento", "bairro",
  "municipio", "uf", "formaPagamento", "servicoFrete", "cupom", "trocoPara",
  "usarSaldo", "codigoIndicacao"];

export async function finalizar(form: FormData) {
  // Cookie httpOnly e curto: os dados são do próprio comprador e somem ao concluir o pedido.
  const digitado = Object.fromEntries(CAMPOS_CHECKOUT.map((campo) => [campo, texto(form, campo).slice(0, 150)]));
  await gravarCookie(COOKIE_RASCUNHO, JSON.stringify(digitado), 600);
  const cep = digitos(form, "cep");
  const volta = cep ? `/checkout?cep=${cep}` : "/checkout";
  const servicoFrete = texto(form, "servicoFrete");
  if (!servicoFrete) await avisar("Escolha a forma de entrega.", volta);
  if (servicoFrete !== "RETIRADA_NA_LOJA") {
    const falta = ["logradouro", "numero", "municipio", "uf"].some((campo) => !texto(form, campo));
    // entrega por bairro não exige CEP; o servidor recusa quando ele é necessário
    if (falta || (!cep && servicoFrete !== "ENTREGA_BAIRRO")) await avisar("Preencha o endereço de entrega.", volta);
  }

  await tentar(volta, async () => {
    const token = await lerCookie(COOKIE_CARRINHO);
    if (!token) redirect("/carrinho");
    const sessao = await lerCookie(COOKIE_CONTA);
    await chamar("POST", `/carrinhos/${token}/finalizar-compra`, {
      usarSaldo: texto(form, "usarSaldo") === "on" && !!sessao,
      codigoIndicacao: opcional(form, "codigoIndicacao"),
      nome: texto(form, "nome"),
      email: texto(form, "email"),
      telefone: opcional(form, "telefone"),
      cpf: digitos(form, "cpf"),
      logradouroEntrega: opcional(form, "logradouro"),
      numeroEntrega: opcional(form, "numero"),
      complementoEntrega: opcional(form, "complemento"),
      bairroEntrega: opcional(form, "bairro"),
      cepEntrega: cep || null,
      municipioEntrega: opcional(form, "municipio"),
      ufEntrega: opcional(form, "uf")?.toUpperCase() ?? null,
      formaPagamento: texto(form, "formaPagamento"),
      servicoFrete,
      cupom: opcional(form, "cupom"),
      trocoPara: texto(form, "formaPagamento") === "DINHEIRO" ? Number(texto(form, "trocoPara").replace(",", ".")) || null : null,
    }, sessao ? { "X-Sessao-Cliente": sessao } : undefined);
    await gravarCookie(COOKIE_PEDIDO, token!, 30 * DIAS);
    await apagarCookie(COOKIE_CARRINHO);
    await apagarCookie(COOKIE_RASCUNHO);
    // PIX e boleto já saem gerados; cartão pede os dados na tela do pedido (nunca passam por este formulário).
    const forma = texto(form, "formaPagamento");
    await gravarCookie("formapag", forma, 2 * DIAS);
    if (forma === "PIX" || forma === "BOLETO") {
      try {
        await chamar("POST", `/carrinhos/${token}/pagamento`, undefined, { "Idempotency-Key": `inicio-${token}-${forma}` });
      } catch (e) {
        // a tela do pedido oferece "tentar de novo"; o pedido já existe
        if (!(e instanceof ErroApi)) throw e;
      }
    }
  });
  redirect("/pedido");
}

export async function pedirAcesso(form: FormData) {
  await tentar("/entrar", async () => {
    await chamar("POST", `/vitrine/${await subdominio()}/acesso`, { email: texto(form, "email") });
  });
  await avisar("Se houver pedidos com esse e-mail, enviamos um link de acesso.", "/entrar");
}

/** O link só é consumido neste POST, para que verificadores de e-mail que abrem URLs não o gastem. */
export async function entrar(form: FormData) {
  await tentar("/entrar", async () => {
    const { sessao } = await chamar<{ sessao: string }>("POST", `/vitrine/${await subdominio()}/acesso/confirmar`, {
      token: texto(form, "token"),
    });
    await gravarCookie(COOKIE_CONTA, sessao, 30 * DIAS);
  });
  redirect("/meus-pedidos");
}

export async function pedirDevolucao(form: FormData) {
  const sessao = await lerCookie(COOKIE_CONTA);
  if (!sessao) redirect("/entrar");
  const pedidoId = Math.trunc(Number(texto(form, "pedidoId")));
  const itens = [...form.keys()]
    .filter((campo) => campo.startsWith("item-"))
    .map((campo) => {
      const itemPedidoId = Number(campo.slice(5));
      const troca = Number(form.get(`troca-${itemPedidoId}`) ?? "");
      return { itemPedidoId, quantidade: Number(texto(form, campo)), varianteTrocaId: troca > 0 ? troca : null };
    })
    .filter((item) => item.quantidade > 0);
  // Lista vazia significaria "o pedido inteiro" para a API: sem nada escolhido, não envia.
  if (itens.length === 0) await avisar("Escolha ao menos um produto para devolver.", "/meus-pedidos");
  const trocas = itens.filter((item) => item.varianteTrocaId !== null).length;
  if (trocas > 0 && trocas < itens.length) {
    await avisar("Para trocar, escolha a nova opção em todos os produtos enviados (zere a quantidade dos demais).", "/meus-pedidos");
  }
  await tentar("/meus-pedidos", async () => {
    await chamar(
      "POST",
      `/vitrine/${await subdominio()}/meus-pedidos/${pedidoId}/devolucao`,
      { motivo: texto(form, "motivo"), itens },
      { "X-Sessao-Cliente": sessao },
    );
  });
  await avisar(`Pedido de ${trocas > 0 ? "troca" : "devolução"} enviado à loja. Acompanhe por aqui e pelo seu e-mail.`, "/meus-pedidos");
}

export async function avaliar(form: FormData) {
  const sessao = await lerCookie(COOKIE_CONTA);
  if (!sessao) redirect("/entrar");
  const pedidoId = Math.trunc(Number(texto(form, "pedidoId")));
  await tentar("/meus-pedidos", async () => {
    await chamar(
      "POST",
      `/vitrine/${await subdominio()}/meus-pedidos/${pedidoId}/avaliacoes`,
      { produtoId: Number(texto(form, "produtoId")), nota: Number(texto(form, "nota")), comentario: opcional(form, "comentario") },
      { "X-Sessao-Cliente": sessao },
    );
  });
  await avisar("Obrigado pela avaliação!", "/meus-pedidos");
}

/** Apaga a identidade do comprador (LGPD); a API recusa enquanto houver pedido ou devolução em andamento. */
export async function excluirConta() {
  const sessao = await lerCookie(COOKIE_CONTA);
  if (!sessao) redirect("/entrar");
  await tentar("/meus-pedidos", async () => {
    await chamar("DELETE", `/vitrine/${await subdominio()}/minha-conta`, undefined, { "X-Sessao-Cliente": sessao });
  });
  // nada do comprador fica no navegador
  for (const cookie of [COOKIE_CONTA, COOKIE_PEDIDO, COOKIE_CARRINHO, COOKIE_RASCUNHO, "formapag"]) await apagarCookie(cookie);
  await avisar("Sua conta foi excluída.", "/");
}

export async function sair() {
  const sessao = await lerCookie(COOKIE_CONTA);
  if (sessao) {
    try {
      await chamar("POST", `/vitrine/${await subdominio()}/sair`, undefined, { "X-Sessao-Cliente": sessao });
    } catch (e) {
      // sessão já inválida: basta apagar o cookie
      if (!(e instanceof ErroApi)) throw e;
    }
    await apagarCookie(COOKIE_CONTA);
  }
  redirect("/");
}

export async function resgatarPontos(form: FormData) {
  const sessao = await lerCookie(COOKIE_CONTA);
  if (!sessao) redirect("/entrar");
  await tentar("/vantagens", async () => {
    await chamar("POST", `/vitrine/${await subdominio()}/fidelidade/resgatar-pontos`, { pontos: Number(texto(form, "pontos")) },
      { "X-Sessao-Cliente": sessao });
  });
  redirect("/vantagens");
}
