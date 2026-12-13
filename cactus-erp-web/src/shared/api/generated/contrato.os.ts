// GERADO por scripts/gerar-contratos.py (os) — não editar à mão.
// Verificação de contrato em compilação: tipos escritos à mão x OpenAPI do backend (os.d.ts).
//  - Request: o que o frontend envia precisa ser aceito pelo backend.
//  - Response: todo campo que o frontend lê precisa existir na resposta (só presença do nome).
import type * as os from '@features/os/types'
import type { components } from './os'

type S = components['schemas']
type Aceito<Enviado, Esperado> = [Enviado] extends [Esperado] ? true : never
type CamposExistem<Manual, Gerado> = [keyof Manual] extends [keyof Gerado] ? true : never

export const os_OsAberturaEquipamentoRequest: Aceito<os.OsAberturaEquipamentoRequest, S['OsAberturaEquipamentoRequest']> = true
export const os_OsAberturaEquipamentoResponse: CamposExistem<os.OsAberturaEquipamentoResponse, S['OsAberturaEquipamentoResponse']> = true
export const os_OsAberturaRequest: Aceito<os.OsAberturaRequest, S['OsAberturaRequest']> = true
export const os_OsAberturaResponse: CamposExistem<os.OsAberturaResponse, S['OsAberturaResponse']> = true
export const os_OsEquipamentoRequest: Aceito<os.OsEquipamentoRequest, S['OsEquipamentoRequest']> = true
export const os_OsEquipamentoResponse: CamposExistem<os.OsEquipamentoResponse, S['OsEquipamentoResponse']> = true
export const os_OsEvolucaoRequest: Aceito<os.OsEvolucaoRequest, S['OsEvolucaoRequest']> = true
export const os_OsEvolucaoResponse: CamposExistem<os.OsEvolucaoResponse, S['OsEvolucaoResponse']> = true
export const os_OsProdutoServicoRequest: Aceito<os.OsProdutoServicoRequest, S['OsProdutoServicoRequest']> = true
export const os_OsProdutoServicoResponse: CamposExistem<os.OsProdutoServicoResponse, S['OsProdutoServicoResponse']> = true
export const os_OsStatusRequest: Aceito<os.OsStatusRequest, S['OsStatusRequest']> = true
export const os_OsStatusResponse: CamposExistem<os.OsStatusResponse, S['OsStatusResponse']> = true
