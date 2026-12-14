import { describe, expect, it } from 'vitest'
import { montarAlertas } from './alertas'
import type { TituloEmAbertoResponse } from '@features/financeiro/types'
import type { SugestaoReposicao } from '@features/estoque/insights'
import type { NotaFiscalEletronicaResponse } from '@features/fiscal/types'
import type { RegistroSincronizacaoResponse } from '@features/sincronizacao/types'

const titulo = (tituloId: number, dataVencimento: string) => ({ tituloId, dataVencimento, valorSaldo: 10 }) as TituloEmAbertoResponse
const item = (produtoId: number, urgencia: SugestaoReposicao['urgencia']) =>
  ({ produtoId, urgencia, diasCobertura: 1, quantidadeSugerida: 5 }) as SugestaoReposicao

describe('alertas do celular', () => {
  it('não mostra regra sem itens', () => {
    expect(montarAlertas({ hoje: '2026-12-14' })).toEqual([])
  })

  it('avisa NF-e rejeitada recente e fila do PDV parada há mais de uma hora', () => {
    const nota = (id: number, dataEmissao: string) => ({ id, dataEmissao, valorTotal: 1 }) as NotaFiscalEletronicaResponse
    const registro = (id: number, dataCriacao: string) =>
      ({ id, dataCriacao, tipoRegistro: 'VENDA_PDV', lojaId: 1, dispositivoId: 'PDV1' }) as RegistroSincronizacaoResponse
    const alertas = montarAlertas({
      hoje: '2026-12-14',
      agora: '2026-12-14T12:00:00Z',
      rejeitadas: [nota(1, '2026-12-12T10:00:00Z'), nota(2, '2026-11-01T10:00:00Z')],
      syncPendentes: [registro(3, '2026-12-14T09:00:00Z'), registro(4, '2026-12-14T11:30:00Z')],
    })
    expect(alertas.map((a) => [a.chave, a.itens.map((i) => i.chave)])).toEqual([
      ['nfe-rejeitada', [1]],
      ['sync-parada', [3]],
    ])
  })

  it('separa vencidos de hoje, ignora o que está só em atenção e põe o grave primeiro', () => {
    const alertas = montarAlertas({
      hoje: '2026-12-14',
      pagar: [titulo(1, '2026-12-14'), titulo(2, '2026-12-01')],
      receber: [titulo(3, '2026-12-01'), titulo(4, '2026-12-14')],
      reposicao: [item(7, 'REPOR_AGORA'), item(8, 'ATENCAO')],
    })
    expect(alertas.map((a) => [a.chave, a.itens.map((i) => i.chave)])).toEqual([
      ['pagar-vencidos', [2]],
      ['pagar-hoje', [1]],
      ['reposicao', [7]],
      ['receber-vencidos', [3]],
    ])
  })
})
