export default function Carregando() {
  return (
    <div className="produto-topo" aria-busy="true">
      <div className="esq" style={{ aspectRatio: "1", borderRadius: 20 }} />
      <div style={{ display: "grid", gap: 14, alignContent: "start" }}>
        <div className="esq" style={{ height: 36, width: "80%" }} />
        <div className="esq" style={{ height: 20, width: "40%" }} />
        <div className="esq" style={{ height: 300, borderRadius: 20 }} />
      </div>
    </div>
  );
}
