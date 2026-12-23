import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { ControleConsultaInfo, SituacaoManifestacaoTag } from './DfeComponentes'
import { consultaLiberada, formatarChave, justificativaValida, manifestacoesDisponiveis } from './dfeTypes'
import type { DfeControleResponse } from './dfeTypes'

const controle: DfeControleResponse = {
  empresaId: 1,
  ambiente: 'HOMOLOGACAO',
  ultimoNsu: '000000000000042',
  maximoNsu: '000000000000042',
  ultimoCodigoStatus: '137',
  ultimoMotivo: 'Nenhum documento localizado',
  ultimaConsulta: '2026-12-23T12:00:00Z',
  proximaConsultaApos: '2026-12-23T13:00:00Z',
  agendamentoAtivo: false,
}

describe('manifestacoesDisponiveis', () => {
  it('oferece ciência e as três conclusivas para quem ainda não manifestou', () => {
    expect(manifestacoesDisponiveis('NAO_MANIFESTADA')).toEqual(['CIENCIA', 'CONFIRMACAO', 'DESCONHECIMENTO', 'NAO_REALIZADA'])
  })

  it('depois da ciência só as conclusivas', () => {
    expect(manifestacoesDisponiveis('CIENCIA')).toEqual(['CONFIRMACAO', 'DESCONHECIMENTO', 'NAO_REALIZADA'])
  })

  it('depois de uma conclusiva nada mais é oferecido', () => {
    for (const situacao of ['CONFIRMADA', 'DESCONHECIDA', 'NAO_REALIZADA'] as const) {
      expect(manifestacoesDisponiveis(situacao)).toEqual([])
    }
  })
})

describe('justificativaValida', () => {
  it('exige de 15 a 255 caracteres (sem contar espaços nas pontas)', () => {
    expect(justificativaValida(undefined)).toBe(false)
    expect(justificativaValida('  curta  ')).toBe(false)
    expect(justificativaValida('Mercadoria nao entregue')).toBe(true)
    expect(justificativaValida('x'.repeat(256))).toBe(false)
  })
})

describe('consultaLiberada', () => {
  const t = new Date('2026-12-23T12:30:00Z').getTime()

  it('bloqueia antes do intervalo e libera depois', () => {
    expect(consultaLiberada('2026-12-23T13:00:00Z', t)).toBe(false)
    expect(consultaLiberada('2026-12-23T12:00:00Z', t)).toBe(true)
    expect(consultaLiberada(null, t)).toBe(true)
  })
})

describe('formatarChave', () => {
  it('agrupa de 4 em 4 dígitos', () => {
    expect(formatarChave('35261011222333000181550010000000101234567890')).toBe('3526 1011 2223 3300 0181 5500 1000 0000 1012 3456 7890')
  })
})

describe('componentes', () => {
  it('mostra o rótulo da situação da manifestação', () => {
    render(<SituacaoManifestacaoTag situacao="NAO_REALIZADA" />)
    expect(screen.getByText('Não realizada')).toBeTruthy()
  })

  it('avisa quando a próxima consulta ainda não está liberada', () => {
    render(<ControleConsultaInfo controle={controle} agora={new Date('2026-12-23T12:30:00Z').getTime()} />)
    expect(screen.getByText(/Próxima consulta só a partir de/)).toBeTruthy()
    expect(screen.getByText(/137 - Nenhum documento localizado/)).toBeTruthy()
  })

  it('mostra o último NSU quando a consulta está liberada', () => {
    render(<ControleConsultaInfo controle={controle} agora={new Date('2026-12-23T14:00:00Z').getTime()} />)
    expect(screen.getByText(/Consulta liberada. Último NSU: 000000000000042/)).toBeTruthy()
  })
})
