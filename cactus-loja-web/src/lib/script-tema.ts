/** Tema inicial: escolha do comprador (localStorage) > modo da loja (claro/escuro) > preferência do sistema. */
export const scriptTema = (modo: "claro" | "escuro" | "auto") =>
  `try{var t=localStorage.getItem("loja:tema");if(!t)t=${JSON.stringify(modo)}!=="auto"?${JSON.stringify(modo)}:matchMedia("(prefers-color-scheme: dark)").matches?"escuro":"claro";document.documentElement.dataset.tema=t}catch(e){}`;
