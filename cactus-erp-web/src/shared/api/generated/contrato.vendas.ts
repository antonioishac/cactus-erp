// GERADO por scripts/gerar-contratos.py (vendas) — não editar à mão.
// Verificação de contrato em compilação: tipos escritos à mão x OpenAPI do backend (vendas.d.ts).
//  - Request: o que o frontend envia precisa ser aceito pelo backend.
//  - Response: todo campo que o frontend lê precisa existir na resposta (só presença do nome).
import type * as vendas from '@features/vendas/types'
import type { components } from './vendas'

type S = components['schemas']
type Aceito<Enviado, Esperado> = [Enviado] extends [Esperado] ? true : never
type CamposExistem<Manual, Gerado> = [keyof Manual] extends [keyof Gerado] ? true : never

export const vendas_ComissaoObjetivoRequest: Aceito<vendas.ComissaoObjetivoRequest, S['ComissaoObjetivoRequest']> = true
export const vendas_ComissaoObjetivoResponse: CamposExistem<vendas.ComissaoObjetivoResponse, S['ComissaoObjetivoResponse']> = true
export const vendas_ComissaoPerfilRequest: Aceito<vendas.ComissaoPerfilRequest, S['ComissaoPerfilRequest']> = true
export const vendas_ComissaoPerfilResponse: CamposExistem<vendas.ComissaoPerfilResponse, S['ComissaoPerfilResponse']> = true
export const vendas_ComissaoVendedorPeriodoResponse: CamposExistem<vendas.ComissaoVendedorPeriodoResponse, S['ComissaoVendedorPeriodoResponse']> = true
export const vendas_GerarVendaDeOrcamentoRequest: Aceito<vendas.GerarVendaDeOrcamentoRequest, S['GerarVendaDeOrcamentoRequest']> = true
export const vendas_NotaFiscalModeloRequest: Aceito<vendas.NotaFiscalModeloRequest, S['NotaFiscalModeloRequest']> = true
export const vendas_NotaFiscalModeloResponse: CamposExistem<vendas.NotaFiscalModeloResponse, S['NotaFiscalModeloResponse']> = true
export const vendas_NotaFiscalTipoRequest: Aceito<vendas.NotaFiscalTipoRequest, S['NotaFiscalTipoRequest']> = true
export const vendas_NotaFiscalTipoResponse: CamposExistem<vendas.NotaFiscalTipoResponse, S['NotaFiscalTipoResponse']> = true
export const vendas_ProdutoMaisVendidoResponse: CamposExistem<vendas.ProdutoMaisVendidoResponse, S['ProdutoMaisVendidoResponse']> = true
export const vendas_VendaComissaoResponse: CamposExistem<vendas.VendaComissaoResponse, S['VendaComissaoResponse']> = true
export const vendas_VendaCondicoesPagamentoRequest: Aceito<vendas.VendaCondicoesPagamentoRequest, S['VendaCondicoesPagamentoRequest']> = true
export const vendas_VendaCondicoesPagamentoResponse: CamposExistem<vendas.VendaCondicoesPagamentoResponse, S['VendaCondicoesPagamentoResponse']> = true
export const vendas_VendaFreteRequest: Aceito<vendas.VendaFreteRequest, S['VendaFreteRequest']> = true
export const vendas_VendaFreteResponse: CamposExistem<vendas.VendaFreteResponse, S['VendaFreteResponse']> = true
export const vendas_VendaItemRequest: Aceito<vendas.VendaItemRequest, S['VendaItemRequest']> = true
export const vendas_VendaItemResponse: CamposExistem<vendas.VendaItemResponse, S['VendaItemResponse']> = true
export const vendas_VendaOrcamentoItemRequest: Aceito<vendas.VendaOrcamentoItemRequest, S['VendaOrcamentoItemRequest']> = true
export const vendas_VendaOrcamentoItemResponse: CamposExistem<vendas.VendaOrcamentoItemResponse, S['VendaOrcamentoItemResponse']> = true
export const vendas_VendaOrcamentoRequest: Aceito<vendas.VendaOrcamentoRequest, S['VendaOrcamentoRequest']> = true
export const vendas_VendaOrcamentoResponse: CamposExistem<vendas.VendaOrcamentoResponse, S['VendaOrcamentoResponse']> = true
export const vendas_VendaPeriodoItemResponse: CamposExistem<vendas.VendaPeriodoItemResponse, S['VendaPeriodoItemResponse']> = true
export const vendas_VendaRequest: Aceito<vendas.VendaRequest, S['VendaRequest']> = true
export const vendas_VendaResponse: CamposExistem<vendas.VendaResponse, S['VendaResponse']> = true
export const vendas_VendedorMetaRequest: Aceito<vendas.VendedorMetaRequest, S['VendedorMetaRequest']> = true
export const vendas_VendedorMetaResponse: CamposExistem<vendas.VendedorMetaResponse, S['VendedorMetaResponse']> = true
export const vendas_VendedorRequest: Aceito<vendas.VendedorRequest, S['VendedorRequest']> = true
export const vendas_VendedorResponse: CamposExistem<vendas.VendedorResponse, S['VendedorResponse']> = true
export const vendas_VendedorRotaRequest: Aceito<vendas.VendedorRotaRequest, S['VendedorRotaRequest']> = true
export const vendas_VendedorRotaResponse: CamposExistem<vendas.VendedorRotaResponse, S['VendedorRotaResponse']> = true
