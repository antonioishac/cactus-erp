"use client";
// Favoritos e vistos recentemente: localStorage, por navegador. Sem servidor, sem conta.
import { useSyncExternalStore } from "react";

type Chave = "favoritos" | "vistos";
const vazio: number[] = [];
const cache = new Map<string, { raw: string; valor: number[] }>();

function ler(chave: Chave): number[] {
  if (typeof window === "undefined") return vazio;
  const raw = window.localStorage.getItem(`loja:${chave}`) ?? "[]";
  const c = cache.get(chave);
  if (c && c.raw === raw) return c.valor;
  let valor: number[] = [];
  try {
    const l = JSON.parse(raw);
    if (Array.isArray(l)) valor = l.filter((n) => Number.isInteger(n));
  } catch {
    // lista corrompida: recomeça vazia
  }
  cache.set(chave, { raw, valor });
  return valor;
}

const ouvintes = new Set<() => void>();
function gravar(chave: Chave, lista: number[]) {
  window.localStorage.setItem(`loja:${chave}`, JSON.stringify(lista));
  ouvintes.forEach((f) => f());
}
function assinar(f: () => void) {
  ouvintes.add(f);
  window.addEventListener("storage", f);
  return () => {
    ouvintes.delete(f);
    window.removeEventListener("storage", f);
  };
}

export const useLista = (chave: Chave) => useSyncExternalStore(assinar, () => ler(chave), () => vazio);

export function alternarFavorito(id: number) {
  const l = ler("favoritos");
  gravar("favoritos", l.includes(id) ? l.filter((x) => x !== id) : [id, ...l]);
}

export function registrarVisto(id: number) {
  const l = ler("vistos");
  if (l[0] === id) return;
  gravar("vistos", [id, ...l.filter((x) => x !== id)].slice(0, 12));
}
