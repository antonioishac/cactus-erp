import { NextResponse } from "next/server";

/** Endereço por CEP via ViaCEP. Qualquer falha devolve {} e o comprador preenche à mão. */
export async function GET(req: Request) {
  const cep = (new URL(req.url).searchParams.get("cep") ?? "").replace(/\D/g, "");
  if (cep.length !== 8) return NextResponse.json({});
  try {
    const r = await fetch(`https://viacep.com.br/ws/${cep}/json/`, { signal: AbortSignal.timeout(2500), next: { revalidate: 86400 } });
    if (!r.ok) return NextResponse.json({});
    const d = await r.json();
    if (d.erro) return NextResponse.json({});
    return NextResponse.json({ logradouro: d.logradouro ?? "", bairro: d.bairro ?? "", municipio: d.localidade ?? "", uf: d.uf ?? "" });
  } catch {
    return NextResponse.json({});
  }
}
