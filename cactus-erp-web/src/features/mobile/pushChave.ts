/** Chave VAPID (base64 URL) no formato que o navegador pede. */
export function chaveParaNavegador(base64Url: string): Uint8Array<ArrayBuffer> {
  const preenchido = base64Url.replace(/-/g, '+').replace(/_/g, '/').padEnd(Math.ceil(base64Url.length / 4) * 4, '=')
  const bruto = atob(preenchido)
  const saida = new Uint8Array(new ArrayBuffer(bruto.length))
  for (let i = 0; i < bruto.length; i++) saida[i] = bruto.charCodeAt(i)
  return saida
}
