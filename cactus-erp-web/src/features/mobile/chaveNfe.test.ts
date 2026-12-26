import { describe, expect, it } from 'vitest'
import { chaveDeAcesso, ehNfe } from './chaveNfe'

const CHAVE = '35261272943624000153550010000001231000001233'

describe('chaveDeAcesso', () => {
  it('aceita digitada com espaços, ID do XML e URL do QR', () => {
    const espacada = CHAVE.replace(/(.{4})/g, '$1 ')
    for (const texto of [espacada, `NFe${CHAVE}`, `https://sefaz.example/qr?p=${CHAVE}|2|1`]) {
      expect(chaveDeAcesso(texto)).toBe(CHAVE)
    }
    expect(ehNfe(CHAVE)).toBe(true)
  })

  it('recusa dígito verificador errado e código de produto', () => {
    expect(chaveDeAcesso(CHAVE.slice(0, 43) + '0')).toBeNull()
    expect(chaveDeAcesso('7891000100103')).toBeNull()
  })
})
