// GERADO por scripts/gerar-contratos.py (seguranca) — não editar à mão.
// Verificação de contrato em compilação: tipos escritos à mão x OpenAPI do backend (seguranca.d.ts).
//  - Request: o que o frontend envia precisa ser aceito pelo backend.
//  - Response: todo campo que o frontend lê precisa existir na resposta (só presença do nome).
import type * as seguranca from '@features/seguranca/types'
import type { components } from './seguranca'

type S = components['schemas']
type Aceito<Enviado, Esperado> = [Enviado] extends [Esperado] ? true : never
type CamposExistem<Manual, Gerado> = [keyof Manual] extends [keyof Gerado] ? true : never

export const seguranca_AlterarSenhaRequest: Aceito<seguranca.AlterarSenhaRequest, S['AlterarSenhaRequest']> = true
export const seguranca_AtribuirFuncionalidadesRequest: Aceito<seguranca.AtribuirFuncionalidadesRequest, S['AtribuirFuncionalidadesRequest']> = true
export const seguranca_FuncionalidadeResponse: CamposExistem<seguranca.FuncionalidadeResponse, S['FuncionalidadeResponse']> = true
export const seguranca_ModuloResponse: CamposExistem<seguranca.ModuloResponse, S['ModuloResponse']> = true
export const seguranca_PapelRequest: Aceito<seguranca.PapelRequest, S['PapelRequest']> = true
export const seguranca_PapelResponse: CamposExistem<seguranca.PapelResponse, S['PapelResponse']> = true
export const seguranca_UsuarioPapelEmpresaRequest: Aceito<seguranca.UsuarioPapelEmpresaRequest, S['UsuarioPapelEmpresaRequest']> = true
export const seguranca_UsuarioPapelEmpresaResponse: CamposExistem<seguranca.UsuarioPapelEmpresaResponse, S['UsuarioPapelEmpresaResponse']> = true
export const seguranca_UsuarioRequest: Aceito<seguranca.UsuarioRequest, S['UsuarioRequest']> = true
export const seguranca_UsuarioResponse: CamposExistem<seguranca.UsuarioResponse, S['UsuarioResponse']> = true
