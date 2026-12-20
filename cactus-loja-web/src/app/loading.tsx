import { EsqueletoCartoes } from "@/components/CartaoProduto";

export default function Carregando() {
  return (
    <div aria-busy="true">
      <div className="esq" style={{ height: 340, borderRadius: 24, marginBottom: 32 }} />
      <div className="esq" style={{ height: 28, width: 240, marginBottom: 18 }} />
      <EsqueletoCartoes n={4} />
    </div>
  );
}
