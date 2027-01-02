/** Link "clique para conversar" do WhatsApp. Número sem DDD ou incompleto devolve `null`. */
export function linkWhatsApp(telefone: string | undefined, texto: string): string | null {
  let numero = (telefone ?? '').replace(/\D/g, '').replace(/^0+/, '')
  if (numero.length === 10 || numero.length === 11) numero = `55${numero}`
  if (!numero.startsWith('55') || numero.length < 12 || numero.length > 13) return null
  return `https://wa.me/${numero}?text=${encodeURIComponent(texto)}`
}

/** Prefere o celular principal; depois qualquer celular; depois o principal. */
export function telefoneParaWhatsApp(
  telefones: { tipoTelefone?: string; numero: string; principal?: boolean }[] | undefined,
): string | undefined {
  const lista = telefones ?? []
  const celular = (t: { tipoTelefone?: string }) => t.tipoTelefone === 'CELULAR'
  return (lista.find((t) => celular(t) && t.principal) ?? lista.find(celular) ?? lista.find((t) => t.principal) ?? lista[0])
    ?.numero
}
