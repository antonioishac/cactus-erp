import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { CredencialResumo } from './CredenciaisIaComponentes'
import type { CredencialResponse } from './credenciaisTypes'

const cred: CredencialResponse = {
  id: 1,
  provedor: 'ANTHROPIC',
  urlBase: null,
  modelo: 'claude-sonnet-5-5',
  chaveMascarada: '****ABCD',
  ativa: true,
  tokensEntradaMes: 1000,
  tokensSaidaMes: 500,
  ultimoTesteEm: null,
  ultimoTesteOk: null,
}

describe('CredencialResumo', () => {
  it('mostra só a chave mascarada e o consumo do mês', () => {
    render(<CredencialResumo credencial={cred} tokensNoMes={1500} limiteMensalTokens={null} />)
    expect(screen.getByText('****ABCD')).toBeTruthy()
    expect(screen.getByText(/1\.500 tokens/)).toBeTruthy()
    expect(screen.getByText('Sem limite')).toBeTruthy()
  })

  it('mostra a parte do limite mensal consumida', () => {
    render(<CredencialResumo credencial={{ ...cred, ativa: false }} tokensNoMes={500} limiteMensalTokens={1000} />)
    expect(screen.getByText(/500 de 1\.000 tokens/)).toBeTruthy()
    expect(screen.getByText(/Desativada/)).toBeTruthy()
  })
})
