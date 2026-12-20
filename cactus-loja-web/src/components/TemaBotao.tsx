"use client";
import { useSyncExternalStore } from "react";
import { IcLua, IcSol } from "@/components/Icones";

const ler = () => (document.documentElement.dataset.tema === "escuro" ? "escuro" : "claro");
const assinar = (f: () => void) => {
  const o = new MutationObserver(f);
  o.observe(document.documentElement, { attributes: true, attributeFilter: ["data-tema"] });
  return () => o.disconnect();
};

/** Alterna claro/escuro. A escolha fica no localStorage; sem escolha, vale a preferência do sistema (script no layout). */
export function TemaBotao() {
  const tema = useSyncExternalStore(assinar, ler, () => "claro");
  const escuro = tema === "escuro";
  return (
    <button
      type="button"
      className="icone-btn so-desk"
      aria-label={escuro ? "Usar tema claro" : "Usar tema escuro"}
      title={escuro ? "Tema claro" : "Tema escuro"}
      onClick={() => {
        const novo = escuro ? "claro" : "escuro";
        document.documentElement.dataset.tema = novo;
        localStorage.setItem("loja:tema", novo);
      }}
    >
      {escuro ? <IcSol /> : <IcLua />}
    </button>
  );
}

export const SCRIPT_TEMA = `try{var t=localStorage.getItem("loja:tema");if(!t)t=matchMedia("(prefers-color-scheme: dark)").matches?"escuro":"claro";document.documentElement.dataset.tema=t}catch(e){}`;
