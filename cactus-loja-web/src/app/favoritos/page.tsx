import { Breadcrumb } from "@/components/Breadcrumb";
import { ProdutosSalvos } from "@/components/ProdutosSalvos";

export const metadata = { title: "Favoritos", robots: { index: false } };

export default function FavoritosPage() {
  return (
    <>
      <Breadcrumb trilha={[{ nome: "Favoritos" }]} />
      <h1 style={{ marginBottom: 20 }}>Meus favoritos</h1>
      <ProdutosSalvos chave="favoritos" vazio limite={24} />
    </>
  );
}
