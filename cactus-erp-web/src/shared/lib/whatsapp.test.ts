import { describe, expect, it } from 'vitest'
import { linkWhatsApp, telefoneParaWhatsApp } from './whatsapp'

describe('whatsapp', () => {
  it('monta o link com o código do país', () => {
    expect(linkWhatsApp('(11) 98765-4321', 'Olá & tchau')).toBe('https://wa.me/5511987654321?text=Ol%C3%A1%20%26%20tchau')
    expect(linkWhatsApp('+55 11 3333-4444', 'x')).toBe('https://wa.me/551133334444?text=x')
  })
  it('recusa número incompleto', () => {
    expect(linkWhatsApp('98765-4321', 'x')).toBeNull()
    expect(linkWhatsApp(undefined, 'x')).toBeNull()
  })
  it('prefere o celular', () => {
    expect(
      telefoneParaWhatsApp([
        { tipoTelefone: 'FIXO', numero: '1', principal: true },
        { tipoTelefone: 'CELULAR', numero: '2' },
      ]),
    ).toBe('2')
  })
})
