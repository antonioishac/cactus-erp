"use client";
import { IcCoracao } from "@/components/Icones";
import { alternarFavorito, useLista } from "@/lib/favoritos";

export function FavoritoBotao({ id, nome, rotulo }: { id: number; nome: string; rotulo?: boolean }) {
  const favoritos = useLista("favoritos");
  const ativo = favoritos.includes(id);
  const texto = ativo ? `Remover ${nome} dos favoritos` : `Adicionar ${nome} aos favoritos`;
  if (rotulo) {
    return (
      <button type="button" className="botao sec btn-fav" aria-pressed={ativo} onClick={() => alternarFavorito(id)}>
        <IcCoracao cheio={ativo} /> {ativo ? "Favoritado" : "Favoritar"}
      </button>
    );
  }
  return (
    <button type="button" className="fav" aria-pressed={ativo} aria-label={texto} title={texto} onClick={() => alternarFavorito(id)}>
      <IcCoracao cheio={ativo} />
    </button>
  );
}
