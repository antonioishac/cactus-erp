import { describe, expect, it } from 'vitest'
import { montarPedido, percentualDoLimite, totalTokens, urlHttpsValida, validarCredencial, type FormularioCredencial } from './credenciais'

const base: FormularioCredencial = { provedor: 'ANTHROPIC', urlBase: '', modelo: 'claude-sonnet-5-5', chave: 'sk-ant-12345678', ativa: true }

describe('credenciais de IA (BYOK)', () => {
  it('aceita um cadastro Anthropic completo', () => {
    expect(validarCredencial(base, false)).toEqual({})
  })

  it('exige a chave ao cadastrar, mas não ao alterar', () => {
    expect(validarCredencial({ ...base, chave: '' }, false).chave).toBeTruthy()
    expect(validarCredencial({ ...base, chave: '' }, true)).toEqual({})
  })

  it('recusa chave curta ou com espaços', () => {
    expect(validarCredencial({ ...base, chave: 'curta' }, false).chave).toBeTruthy()
    expect(validarCredencial({ ...base, chave: 'tem espaço 12345' }, false).chave).toBeTruthy()
  })

  it('exige modelo', () => {
    expect(validarCredencial({ ...base, modelo: ' ' }, false).modelo).toBeTruthy()
  })

  it('OpenAI compatível exige URL https sem porta, credencial ou query', () => {
    const f = { ...base, provedor: 'OPENAI_COMPATIVEL' as const }
    expect(validarCredencial({ ...f, urlBase: '' }, false).urlBase).toBeTruthy()
    for (const ruim of ['http://api.exemplo.com/v1', 'https://api.exemplo.com:8443/v1', 'https://u:p@api.exemplo.com', 'https://api.exemplo.com/v1?x=1', 'nada']) {
      expect(urlHttpsValida(ruim)).toBe(false)
    }
    expect(validarCredencial({ ...f, urlBase: 'https://api.exemplo.com/v1' }, false)).toEqual({})
  })

  it('o pedido omite a chave em branco e a URL do provedor que não usa', () => {
    expect(montarPedido({ ...base, chave: '  ', urlBase: 'https://x.com' })).toEqual({
      provedor: 'ANTHROPIC',
      urlBase: undefined,
      modelo: 'claude-sonnet-5-5',
      chave: undefined,
      ativa: true,
    })
    expect(montarPedido({ ...base, provedor: 'OPENAI_COMPATIVEL', urlBase: ' https://x.com/v1 ' }).urlBase).toBe('https://x.com/v1')
  })

  it('soma tokens e calcula a parte do limite', () => {
    expect(totalTokens({ tokensEntradaMes: 10, tokensSaidaMes: 5 })).toBe(15)
    expect(percentualDoLimite(50, 200)).toBe(25)
    expect(percentualDoLimite(500, 200)).toBe(100)
    expect(percentualDoLimite(5, null)).toBeNull()
  })
})
