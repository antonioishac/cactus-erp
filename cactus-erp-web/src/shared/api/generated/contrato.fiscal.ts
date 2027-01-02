// GERADO por scripts/gerar-contratos.py (fiscal) — não editar à mão.
// Verificação de contrato em compilação: tipos escritos à mão x OpenAPI do backend (fiscal.d.ts).
//  - Request: o que o frontend envia precisa ser aceito pelo backend.
//  - Response: todo campo que o frontend lê precisa existir na resposta (só presença do nome).
import type * as fiscal from '@features/fiscal/types'
import type { components } from './fiscal'

type S = components['schemas']
type Aceito<Enviado, Esperado> = [Enviado] extends [Esperado] ? true : never
type CamposExistem<Manual, Gerado> = [keyof Manual] extends [keyof Gerado] ? true : never

export const fiscal_CancelarMdfeRequest: Aceito<fiscal.CancelarMdfeRequest, S['CancelarMdfeRequest']> = true
export const fiscal_CancelarNotaFiscalRequest: Aceito<fiscal.CancelarNotaFiscalRequest, S['CancelarNotaFiscalRequest']> = true
export const fiscal_CartaCorrecaoRequest: Aceito<fiscal.CartaCorrecaoRequest, S['CartaCorrecaoRequest']> = true
export const fiscal_CartaCorrecaoResponse: CamposExistem<fiscal.CartaCorrecaoResponse, S['CartaCorrecaoResponse']> = true
export const fiscal_CteCabecalhoResponse: CamposExistem<fiscal.CteCabecalhoResponse, S['CteCabecalhoResponse']> = true
export const fiscal_CteComponenteResponse: CamposExistem<fiscal.CteComponenteResponse, S['CteComponenteResponse']> = true
export const fiscal_EncerrarMdfeRequest: Aceito<fiscal.EncerrarMdfeRequest, S['EncerrarMdfeRequest']> = true
export const fiscal_GerarCteComponenteRequest: Aceito<fiscal.GerarCteComponenteRequest, S['GerarCteComponenteRequest']> = true
export const fiscal_GerarCteDeVendaRequest: Aceito<fiscal.GerarCteDeVendaRequest, S['GerarCteDeVendaRequest']> = true
export const fiscal_GerarMdfeCargaPropriaRequest: Aceito<fiscal.GerarMdfeCargaPropriaRequest, S['GerarMdfeCargaPropriaRequest']> = true
export const fiscal_NfeDisponivelMdfe: CamposExistem<fiscal.NfeDisponivelMdfe, S['NfeDisponivelMdfeResponse']> = true
export const fiscal_GerarMdfeRequest: Aceito<fiscal.GerarMdfeRequest, S['GerarMdfeRequest']> = true
export const fiscal_GerarNotaServicoRequest: Aceito<fiscal.GerarNotaServicoRequest, S['GerarNotaServicoRequest']> = true
export const fiscal_InutilizacaoNumeracaoNfeResponse: CamposExistem<fiscal.InutilizacaoNumeracaoNfeResponse, S['InutilizacaoNumeracaoNfeResponse']> = true
export const fiscal_InutilizarNumeracaoNfeRequest: Aceito<fiscal.InutilizarNumeracaoNfeRequest, S['InutilizarNumeracaoNfeRequest']> = true
export const fiscal_ListaServicoMunicipalRequest: Aceito<fiscal.ListaServicoMunicipalRequest, S['ListaServicoMunicipalRequest']> = true
export const fiscal_ListaServicoMunicipalResponse: CamposExistem<fiscal.ListaServicoMunicipalResponse, S['ListaServicoMunicipalResponse']> = true
export const fiscal_MdfeCabecalhoResponse: CamposExistem<fiscal.MdfeCabecalhoResponse, S['MdfeCabecalhoResponse']> = true
export const fiscal_MdfeDocumentoVinculadoResponse: CamposExistem<fiscal.MdfeDocumentoVinculadoResponse, S['MdfeDocumentoVinculadoResponse']> = true
export const fiscal_NotaFiscalEletronicaItemResponse: CamposExistem<fiscal.NotaFiscalEletronicaItemResponse, S['NotaFiscalEletronicaItemResponse']> = true
export const fiscal_NotaFiscalEletronicaResponse: CamposExistem<fiscal.NotaFiscalEletronicaResponse, S['NotaFiscalEletronicaResponse']> = true
export const fiscal_NotaFiscalServicoItemResponse: CamposExistem<fiscal.NotaFiscalServicoItemResponse, S['NotaFiscalServicoItemResponse']> = true
export const fiscal_NotaFiscalServicoResponse: CamposExistem<fiscal.NotaFiscalServicoResponse, S['NotaFiscalServicoResponse']> = true
