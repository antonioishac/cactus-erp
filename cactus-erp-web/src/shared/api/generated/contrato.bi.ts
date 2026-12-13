// GERADO por scripts/gerar-contratos.py (bi) — não editar à mão.
// Verificação de contrato em compilação: tipos escritos à mão x OpenAPI do backend (bi.d.ts).
//  - Request: o que o frontend envia precisa ser aceito pelo backend.
//  - Response: todo campo que o frontend lê precisa existir na resposta (só presença do nome).
import type * as bi from '@features/bi/types'
import type { components } from './bi'

type S = components['schemas']
type Aceito<Enviado, Esperado> = [Enviado] extends [Esperado] ? true : never
type CamposExistem<Manual, Gerado> = [keyof Manual] extends [keyof Gerado] ? true : never

export const bi_ComprasFornecedorIndicadorResponse: CamposExistem<bi.ComprasFornecedorIndicadorResponse, S['ComprasFornecedorIndicadorResponse']> = true
export const bi_CurvaAbcIndicadorResponse: CamposExistem<bi.CurvaAbcIndicadorResponse, S['CurvaAbcIndicadorResponse']> = true
export const bi_EstoqueValorIndicadorResponse: CamposExistem<bi.EstoqueValorIndicadorResponse, S['EstoqueValorIndicadorResponse']> = true
export const bi_EtlExecucaoRequest: Aceito<bi.EtlExecucaoRequest, S['EtlExecucaoRequest']> = true
export const bi_FaturamentoDiarioIndicadorResponse: CamposExistem<bi.FaturamentoDiarioIndicadorResponse, S['FaturamentoDiarioIndicadorResponse']> = true
export const bi_FaturamentoDimensaoItemResponse: CamposExistem<bi.FaturamentoDimensaoItemResponse, S['FaturamentoDimensaoItemResponse']> = true
export const bi_FaturamentoDimensaoResponse: CamposExistem<bi.FaturamentoDimensaoResponse, S['FaturamentoDimensaoResponse']> = true
export const bi_FaturamentoIndicadorResponse: CamposExistem<bi.FaturamentoIndicadorResponse, S['FaturamentoIndicadorResponse']> = true
export const bi_PeriodoResponse: CamposExistem<bi.PeriodoResponse, S['PeriodoResponse']> = true
