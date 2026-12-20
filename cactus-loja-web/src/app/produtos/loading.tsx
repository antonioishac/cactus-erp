import { EsqueletoCartoes } from "@/components/CartaoProduto";

export default function Carregando() {
  return (
    <div aria-busy="true">
      <div className="esq" style={{ height: 36, width: 220, marginBottom: 24 }} />
      <div className="lista-layout">
        <div className="esq" style={{ height: 520, borderRadius: 14 }} />
        <EsqueletoCartoes n={9} />
      </div>
    </div>
  );
}
