import { describe, expect, it } from 'vitest'
import { chaveParaNavegador } from './pushChave'

describe('chaveParaNavegador', () => {
  it('converte base64 URL (sem preenchimento) nos bytes da chave', () => {
    // 'BP4z' = 0x04 0xFE 0x33; "-" e "_" viram "+" e "/"
    expect([...chaveParaNavegador('BP4z')]).toEqual([0x04, 0xfe, 0x33])
    expect([...chaveParaNavegador('-_8')]).toEqual([0xfb, 0xff])
  })
})
