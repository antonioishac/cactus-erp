// GERADO por scripts/gerar-contratos.py (compras) — não editar à mão.
// Verificação de contrato em compilação: tipos escritos à mão x OpenAPI do backend (compras.d.ts).
//  - Request: o que o frontend envia precisa ser aceito pelo backend.
//  - Response: todo campo que o frontend lê precisa existir na resposta (só presença do nome).
import type * as compras from '@features/compras/types'
import type { components } from './compras'

type S = components['schemas']
type Aceito<Enviado, Esperado> = [Enviado] extends [Esperado] ? true : never
type CamposExistem<Manual, Gerado> = [keyof Manual] extends [keyof Gerado] ? true : never

export const compras_ConfiguracaoComprasEmpresaRequest: Aceito<compras.ConfiguracaoComprasEmpresaRequest, S['ConfiguracaoComprasEmpresaRequest']> = true
export const compras_ConfiguracaoComprasEmpresaResponse: CamposExistem<compras.ConfiguracaoComprasEmpresaResponse, S['ConfiguracaoComprasEmpresaResponse']> = true
export const compras_CotacaoCompraRequest: Aceito<compras.CotacaoCompraRequest, S['CotacaoCompraRequest']> = true
export const compras_CotacaoCompraResponse: CamposExistem<compras.CotacaoCompraResponse, S['CotacaoCompraResponse']> = true
export const compras_FornecedorCotacaoItemRequest: Aceito<compras.FornecedorCotacaoItemRequest, S['FornecedorCotacaoItemRequest']> = true
export const compras_FornecedorCotacaoItemResponse: CamposExistem<compras.FornecedorCotacaoItemResponse, S['FornecedorCotacaoItemResponse']> = true
export const compras_FornecedorCotacaoRequest: Aceito<compras.FornecedorCotacaoRequest, S['FornecedorCotacaoRequest']> = true
export const compras_FornecedorCotacaoResponse: CamposExistem<compras.FornecedorCotacaoResponse, S['FornecedorCotacaoResponse']> = true
export const compras_GerarPedidoDeCotacaoRequest: Aceito<compras.GerarPedidoDeCotacaoRequest, S['GerarPedidoDeCotacaoRequest']> = true
export const compras_PedidoCompraItemRequest: Aceito<compras.PedidoCompraItemRequest, S['PedidoCompraItemRequest']> = true
export const compras_PedidoCompraItemResponse: CamposExistem<compras.PedidoCompraItemResponse, S['PedidoCompraItemResponse']> = true
export const compras_PedidoCompraRequest: Aceito<compras.PedidoCompraRequest, S['PedidoCompraRequest']> = true
export const compras_PedidoCompraResponse: CamposExistem<compras.PedidoCompraResponse, S['PedidoCompraResponse']> = true
export const compras_RecebimentoCompraItemRequest: Aceito<compras.RecebimentoCompraItemRequest, S['RecebimentoCompraItemRequest']> = true
export const compras_RecebimentoCompraItemResponse: CamposExistem<compras.RecebimentoCompraItemResponse, S['RecebimentoCompraItemResponse']> = true
export const compras_RecebimentoCompraRequest: Aceito<compras.RecebimentoCompraRequest, S['RecebimentoCompraRequest']> = true
export const compras_RecebimentoCompraResponse: CamposExistem<compras.RecebimentoCompraResponse, S['RecebimentoCompraResponse']> = true
export const compras_RequisicaoCompraItemRequest: Aceito<compras.RequisicaoCompraItemRequest, S['RequisicaoCompraItemRequest']> = true
export const compras_RequisicaoCompraItemResponse: CamposExistem<compras.RequisicaoCompraItemResponse, S['RequisicaoCompraItemResponse']> = true
export const compras_RequisicaoCompraRequest: Aceito<compras.RequisicaoCompraRequest, S['RequisicaoCompraRequest']> = true
export const compras_RequisicaoCompraResponse: CamposExistem<compras.RequisicaoCompraResponse, S['RequisicaoCompraResponse']> = true
