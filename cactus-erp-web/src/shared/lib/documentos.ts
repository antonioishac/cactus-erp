import type { Rule } from 'antd/es/form'

function soDigitos(valor: unknown): string {
  return String(valor ?? '').replace(/\D/g, '')
}

function todosIguais(d: string): boolean {
  return /^(\d)\1+$/.test(d)
}

/** Valida CPF pelos dígitos verificadores (11 dígitos, não repetidos). */
export function cpfValido(valor: unknown): boolean {
  const d = soDigitos(valor)
  if (d.length !== 11 || todosIguais(d)) return false
  for (const tamanho of [9, 10]) {
    let soma = 0
    for (let i = 0; i < tamanho; i++) soma += Number(d[i]) * (tamanho + 1 - i)
    const dv = ((soma * 10) % 11) % 10
    if (dv !== Number(d[tamanho])) return false
  }
  return true
}

/** Valida CNPJ numérico ou alfanumérico (12 posições [0-9A-Z] e 2 dígitos verificadores). */
export function cnpjValido(valor: unknown): boolean {
  const d = String(valor ?? '').replace(/[.\-/\s]/g, '').toUpperCase()
  if (!/^[0-9A-Z]{12}\d{2}$/.test(d) || /^(.)\1+$/.test(d)) return false
  for (const tamanho of [12, 13]) {
    let soma = 0
    let peso = tamanho - 7
    for (let i = 0; i < tamanho; i++) {
      soma += (d.charCodeAt(i) - 48) * peso
      peso = peso === 2 ? 9 : peso - 1
    }
    const dv = soma % 11 < 2 ? 0 : 11 - (soma % 11)
    if (dv !== Number(d[tamanho])) return false
  }
  return true
}

/**
 * Regras do antd: só avisam (`warningOnly`) para não impedir a edição de cadastros legados/migrados
 * com documento fora do padrão; o dado digitado é validado quando preenchido.
 */
export const regraCpf: Rule = {
  warningOnly: true,
  validator: (_, v) => (!v || cpfValido(v) ? Promise.resolve() : Promise.reject(new Error('CPF inválido (dígitos verificadores não conferem)'))),
}
export const regraCnpj: Rule = {
  warningOnly: true,
  validator: (_, v) => (!v || cnpjValido(v) ? Promise.resolve() : Promise.reject(new Error('CNPJ inválido (dígitos verificadores não conferem)'))),
}
