"use client";
import { createContext, useContext, type ComponentProps } from "react";
import Image from "next/image";

const LojaCtx = createContext<string>("");

/** Informa a loja aos <ImagemLoja>: o otimizador de imagens do Next busca /imagens/N sem o Host da requisição. */
export function LojaProvider({ subdominio, children }: { subdominio: string; children: React.ReactNode }) {
  return <LojaCtx.Provider value={subdominio}>{children}</LojaCtx.Provider>;
}

/** `next/image` para fotos da loja (/imagens/N, /banner/N): acrescenta `?l=<loja>` para a rota servir a loja certa. */
export function ImagemLoja({ src, ...resto }: ComponentProps<typeof Image> & { src: string }) {
  const loja = useContext(LojaCtx);
  const url = loja && /^\/(imagens|banner)\//.test(src) ? `${src}${src.includes("?") ? "&" : "?"}l=${encodeURIComponent(loja)}` : src;
  // eslint-disable-next-line jsx-a11y/alt-text
  return <Image src={url} {...resto} />;
}
