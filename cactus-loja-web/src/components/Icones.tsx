import type { ReactNode, SVGProps } from "react";

function Base({ children, ...p }: SVGProps<SVGSVGElement> & { children: ReactNode }) {
  return (
    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" focusable="false" {...p}>
      {children}
    </svg>
  );
}
type P = SVGProps<SVGSVGElement>;
export const IcBusca = (p: P) => <Base {...p}><circle cx="11" cy="11" r="7" /><path d="m20 20-3.5-3.5" /></Base>;
export const IcCarrinho = (p: P) => <Base {...p}><path d="M3 4h2l2.2 11.2a2 2 0 0 0 2 1.6h7.6a2 2 0 0 0 2-1.5L20 8H6" /><circle cx="10" cy="20" r="1.2" /><circle cx="17" cy="20" r="1.2" /></Base>;
export const IcUsuario = (p: P) => <Base {...p}><circle cx="12" cy="8" r="4" /><path d="M4 21c0-4 3.6-7 8-7s8 3 8 7" /></Base>;
export const IcCoracao = ({ cheio, ...p }: P & { cheio?: boolean }) => <Base {...p} fill={cheio ? "currentColor" : "none"}><path d="M12 20.5s-7.5-4.6-9.2-9.4C1.6 7.7 3.7 4.5 7 4.500c2 0 3.5 1 5 3 1.5-2 3-3 5-3 3.3 0 5.4 3.2 4.2 6.6-1.7 4.8-9.2 9.4-9.2 9.400z" /></Base>;
export const IcMenu = (p: P) => <Base {...p}><path d="M4 7h16M4 12h16M4 17h16" /></Base>;
export const IcFechar = (p: P) => <Base {...p}><path d="M6 6l12 12M18 6 6 18" /></Base>;
export const IcCaminhao = (p: P) => <Base {...p}><path d="M2 6h11v10H2zM13 9h4l3 3v4h-7" /><circle cx="6.5" cy="17.5" r="1.8" /><circle cx="16.5" cy="17.5" r="1.8" /></Base>;
export const IcEscudo = (p: P) => <Base {...p}><path d="M12 3 4 6v6c0 4.5 3.3 7.8 8 9 4.7-1.2 8-4.5 8-9V6z" /><path d="m9 12 2.2 2.200L15.5 10" /></Base>;
export const IcCartao = (p: P) => <Base {...p}><rect x="2.5" y="5" width="19" height="14" rx="2.5" /><path d="M2.5 10h19M6 15h4" /></Base>;
export const IcTroca = (p: P) => <Base {...p}><path d="M4 8h13l-3-3M20 16H7l3 3" /></Base>;
export const IcPix = (p: P) => <Base {...p}><path d="m12 3 4.5 4.500L12 12 7.5 7.500zM12 12l4.5 4.500L12 21l-4.5-4.500zM3 12l4.5-4.500M21 12l-4.5-4.500M3 12l4.5 4.500M21 12l-4.5 4.5" /></Base>;
export const IcPacote = (p: P) => <Base {...p}><path d="m3 7.5 9-4.5 9 4.500v9L12 21l-9-4.500z" /><path d="m3 7.5 9 4.5 9-4.500M12 12v9" /></Base>;
export const IcEtiqueta = (p: P) => <Base {...p}><path d="M3 12V4h8l10 10-8 8z" /><circle cx="7.5" cy="8.5" r="1.2" /></Base>;
export const IcSol = (p: P) => <Base {...p}><circle cx="12" cy="12" r="4" /><path d="M12 2v2M12 20v2M4.9 4.900l1.4 1.400M17.7 17.700l1.4 1.400M2 12h2M20 12h2M4.9 19.100l1.4-1.400M17.7 6.300l1.4-1.4" /></Base>;
export const IcLua = (p: P) => <Base {...p}><path d="M20 14.500A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.500z" /></Base>;
export const IcCheck = (p: P) => <Base {...p}><path d="m5 12.5 4.5 4.500L19 7.5" /></Base>;
export const IcFiltro = (p: P) => <Base {...p}><path d="M4 6h16M7 12h10M10 18h4" /></Base>;
export const IcImagem = (p: P) => <Base {...p}><rect x="3" y="4" width="18" height="16" rx="3" /><circle cx="9" cy="10" r="1.8" /><path d="m21 16-5-5-8 9" /></Base>;
export const IcLupa = (p: P) => <Base {...p}><circle cx="11" cy="11" r="7" /><path d="m20 20-3.5-3.500M11 8v6M8 11h6" /></Base>;
export const IcAlerta = (p: P) => <Base {...p}><path d="M12 3 2 20h20z" /><path d="M12 10v4M12 17.500v.01" /></Base>;
export const IcSeta = ({ dir, ...p }: P & { dir?: "e" | "d" }) => <Base {...p}><path d={dir === "e" ? "m15 5-7 7 7 7" : "m9 5 7 7-7 7"} /></Base>;
export const IcCelular = (p: P) => <Base {...p}><rect x="7" y="2.5" width="10" height="19" rx="2.5" /><path d="M11 18.500h2" /></Base>;
export const IcCasa = (p: P) => <Base {...p}><path d="m3 11 9-8 9 8M5 10v10h14V10" /></Base>;
