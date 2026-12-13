// GERADO por scripts/gerar-contratos.py (documentos) — não editar à mão.
// Verificação de contrato em compilação: tipos escritos à mão x OpenAPI do backend (documentos.d.ts).
//  - Request: o que o frontend envia precisa ser aceito pelo backend.
//  - Response: todo campo que o frontend lê precisa existir na resposta (só presença do nome).
import type * as ged from '@features/ged/types'
import type { components } from './documentos'

type S = components['schemas']
type Aceito<Enviado, Esperado> = [Enviado] extends [Esperado] ? true : never
type CamposExistem<Manual, Gerado> = [keyof Manual] extends [keyof Gerado] ? true : never

export const ged_DocumentoRequest: Aceito<ged.DocumentoRequest, S['DocumentoRequest']> = true
export const ged_DocumentoResponse: CamposExistem<ged.DocumentoResponse, S['DocumentoResponse']> = true
export const ged_DocumentoVersaoResponse: CamposExistem<ged.DocumentoVersaoResponse, S['DocumentoVersaoResponse']> = true
export const ged_PastaDocumentoRequest: Aceito<ged.PastaDocumentoRequest, S['PastaDocumentoRequest']> = true
export const ged_PastaDocumentoResponse: CamposExistem<ged.PastaDocumentoResponse, S['PastaDocumentoResponse']> = true
export const ged_TipoDocumentoRequest: Aceito<ged.TipoDocumentoRequest, S['TipoDocumentoRequest']> = true
export const ged_TipoDocumentoResponse: CamposExistem<ged.TipoDocumentoResponse, S['TipoDocumentoResponse']> = true
