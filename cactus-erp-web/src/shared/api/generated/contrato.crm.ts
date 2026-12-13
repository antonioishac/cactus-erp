// GERADO por scripts/gerar-contratos.py (crm) — não editar à mão.
// Verificação de contrato em compilação: tipos escritos à mão x OpenAPI do backend (crm.d.ts).
//  - Request: o que o frontend envia precisa ser aceito pelo backend.
//  - Response: todo campo que o frontend lê precisa existir na resposta (só presença do nome).
import type * as crm from '@features/crm/types'
import type { components } from './crm'

type S = components['schemas']
type Aceito<Enviado, Esperado> = [Enviado] extends [Esperado] ? true : never
type CamposExistem<Manual, Gerado> = [keyof Manual] extends [keyof Gerado] ? true : never

export const crm_AtividadeRequest: Aceito<crm.AtividadeRequest, S['AtividadeRequest']> = true
export const crm_AtividadeResponse: CamposExistem<crm.AtividadeResponse, S['AtividadeResponse']> = true
export const crm_ConverterLeadRequest: Aceito<crm.ConverterLeadRequest, S['ConverterLeadRequest']> = true
export const crm_DesqualificarLeadRequest: Aceito<crm.DesqualificarLeadRequest, S['DesqualificarLeadRequest']> = true
export const crm_EstagioFunilRequest: Aceito<crm.EstagioFunilRequest, S['EstagioFunilRequest']> = true
export const crm_EstagioFunilResponse: CamposExistem<crm.EstagioFunilResponse, S['EstagioFunilResponse']> = true
export const crm_FunilEstagioResponse: CamposExistem<crm.FunilEstagioResponse, S['FunilEstagioResponse']> = true
export const crm_InteracaoRequest: Aceito<crm.InteracaoRequest, S['InteracaoRequest']> = true
export const crm_InteracaoResponse: CamposExistem<crm.InteracaoResponse, S['InteracaoResponse']> = true
export const crm_LeadRequest: Aceito<crm.LeadRequest, S['LeadRequest']> = true
export const crm_LeadResponse: CamposExistem<crm.LeadResponse, S['LeadResponse']> = true
export const crm_MoverEstagioRequest: Aceito<crm.MoverEstagioRequest, S['MoverEstagioRequest']> = true
export const crm_OportunidadeRequest: Aceito<crm.OportunidadeRequest, S['OportunidadeRequest']> = true
export const crm_OportunidadeResponse: CamposExistem<crm.OportunidadeResponse, S['OportunidadeResponse']> = true
