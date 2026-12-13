// GERADO por scripts/gerar-contratos.py (contabilidade) — não editar à mão.
// Verificação de contrato em compilação: tipos escritos à mão x OpenAPI do backend (contabilidade.d.ts).
//  - Request: o que o frontend envia precisa ser aceito pelo backend.
//  - Response: todo campo que o frontend lê precisa existir na resposta (só presença do nome).
import type * as contabilidade from '@features/contabilidade/types'
import type { components } from './contabilidade'

type S = components['schemas']
type Aceito<Enviado, Esperado> = [Enviado] extends [Esperado] ? true : never
type CamposExistem<Manual, Gerado> = [keyof Manual] extends [keyof Gerado] ? true : never

export const contabilidade_BalanceteItemResponse: CamposExistem<contabilidade.BalanceteItemResponse, S['BalanceteItemResponse']> = true
export const contabilidade_CentroCustoRequest: Aceito<contabilidade.CentroCustoRequest, S['CentroCustoRequest']> = true
export const contabilidade_CentroCustoResponse: CamposExistem<contabilidade.CentroCustoResponse, S['CentroCustoResponse']> = true
export const contabilidade_EstornarLancamentoRequest: Aceito<contabilidade.EstornarLancamentoRequest, S['EstornarLancamentoRequest']> = true
export const contabilidade_LancamentoContabilRequest: Aceito<contabilidade.LancamentoContabilRequest, S['LancamentoContabilRequest']> = true
export const contabilidade_LancamentoContabilResponse: CamposExistem<contabilidade.LancamentoContabilResponse, S['LancamentoContabilResponse']> = true
export const contabilidade_PartidaContabilRequest: Aceito<contabilidade.PartidaContabilRequest, S['PartidaContabilRequest']> = true
export const contabilidade_PartidaContabilResponse: CamposExistem<contabilidade.PartidaContabilResponse, S['PartidaContabilResponse']> = true
export const contabilidade_PlanoContaRequest: Aceito<contabilidade.PlanoContaRequest, S['PlanoContaRequest']> = true
export const contabilidade_PlanoContaResponse: CamposExistem<contabilidade.PlanoContaResponse, S['PlanoContaResponse']> = true
export const contabilidade_RazaoItemResponse: CamposExistem<contabilidade.RazaoItemResponse, S['RazaoItemResponse']> = true
export const contabilidade_RegraContabilizacaoRequest: Aceito<contabilidade.RegraContabilizacaoRequest, S['RegraContabilizacaoRequest']> = true
export const contabilidade_RegraContabilizacaoResponse: CamposExistem<contabilidade.RegraContabilizacaoResponse, S['RegraContabilizacaoResponse']> = true
export const contabilidade_RegraPartidaRequest: Aceito<contabilidade.RegraPartidaRequest, S['RegraPartidaRequest']> = true
export const contabilidade_RegraPartidaResponse: CamposExistem<contabilidade.RegraPartidaResponse, S['RegraPartidaResponse']> = true
