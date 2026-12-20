import Link from "next/link";
import { IcLupa } from "@/components/Icones";

export default function NaoEncontrado() {
  return (
    <div className="vazio" style={{ marginTop: 24 }}>
      <span className="ilustra"><IcLupa /></span>
      <h1 style={{ fontSize: "1.6rem" }}>Página não encontrada</h1>
      <p>O endereço pode ter mudado ou o produto não está mais disponível.</p>
      <div className="linha" style={{ justifyContent: "center" }}>
        <Link href="/" className="botao">Voltar ao início</Link>
        <Link href="/produtos" className="botao sec">Ver produtos</Link>
      </div>
    </div>
  );
}
