import Script from "next/script";

/**
 * GA4/GTM e Meta Pixel da loja. Os ids já chegam validados por formato (tema-loja.ts) e entram no script como JSON;
 * nada digitado pelo lojista vira código. Respeita "Do Not Track" do navegador.
 */
export function Rastreio({ analyticsId, pixelId }: { analyticsId: string | null; pixelId: string | null }) {
  if (!analyticsId && !pixelId) return null;
  const ga = analyticsId
    ? analyticsId.startsWith("GTM-")
      ? `(function(w,d,s,l,i){w[l]=w[l]||[];w[l].push({'gtm.start':Date.now(),event:'gtm.js'});var f=d.getElementsByTagName(s)[0],j=d.createElement(s);j.async=true;j.src='https://www.googletagmanager.com/gtm.js?id='+i;f.parentNode.insertBefore(j,f)})(window,document,'script','dataLayer',${JSON.stringify(analyticsId)});`
      : `window.dataLayer=window.dataLayer||[];function gtag(){dataLayer.push(arguments)}gtag('js',new Date());gtag('config',${JSON.stringify(analyticsId)});var s=document.createElement('script');s.async=true;s.src='https://www.googletagmanager.com/gtag/js?id='+encodeURIComponent(${JSON.stringify(analyticsId)});document.head.appendChild(s);`
    : "";
  const px = pixelId
    ? `!function(f,b,e,v,n,t,s){if(f.fbq)return;n=f.fbq=function(){n.callMethod?n.callMethod.apply(n,arguments):n.queue.push(arguments)};if(!f._fbq)f._fbq=n;n.push=n;n.loaded=!0;n.version='2.0';n.queue=[];t=b.createElement(e);t.async=!0;t.src=v;s=b.getElementsByTagName(e)[0];s.parentNode.insertBefore(t,s)}(window,document,'script','https://connect.facebook.net/en_US/fbevents.js');fbq('init',${JSON.stringify(pixelId)});fbq('track','PageView');`
    : "";
  return (
    <Script id="rastreio-loja" strategy="afterInteractive">
      {`if(navigator.doNotTrack!=="1"){${ga}${px}}`}
    </Script>
  );
}
