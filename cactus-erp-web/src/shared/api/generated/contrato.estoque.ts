// GERADO por scripts/gerar-contratos.py (estoque) — não editar à mão.
// Verificação de contrato em compilação: tipos escritos à mão x OpenAPI do backend (estoque.d.ts).
//  - Request: o que o frontend envia precisa ser aceito pelo backend.
//  - Response: todo campo que o frontend lê precisa existir na resposta (só presença do nome).
import type * as estoque from '@features/estoque/types'
import type { components } from './estoque'

type S = components['schemas']
type Aceito<Enviado, Esperado> = [Enviado] extends [Esperado] ? true : never
type CamposExistem<Manual, Gerado> = [keyof Manual] extends [keyof Gerado] ? true : never

export const estoque_BaixarKitRequest: Aceito<estoque.BaixarKitRequest, S['BaixarKitRequest']> = true
export const estoque_ConfiguracaoEstoqueEmpresaRequest: Aceito<estoque.ConfiguracaoEstoqueEmpresaRequest, S['ConfiguracaoEstoqueEmpresaRequest']> = true
export const estoque_ConfiguracaoEstoqueEmpresaResponse: CamposExistem<estoque.ConfiguracaoEstoqueEmpresaResponse, S['ConfiguracaoEstoqueEmpresaResponse']> = true
export const estoque_CurvaAbcItemResponse: CamposExistem<estoque.CurvaAbcItemResponse, S['CurvaAbcItemResponse']> = true
export const estoque_DepositoRequest: Aceito<estoque.DepositoRequest, S['DepositoRequest']> = true
export const estoque_DepositoResponse: CamposExistem<estoque.DepositoResponse, S['DepositoResponse']> = true
export const estoque_EstoqueMovimentoRequest: Aceito<estoque.EstoqueMovimentoRequest, S['EstoqueMovimentoRequest']> = true
export const estoque_EstoqueMovimentoResponse: CamposExistem<estoque.EstoqueMovimentoResponse, S['EstoqueMovimentoResponse']> = true
export const estoque_InventarioFisicoAbrirRequest: Aceito<estoque.InventarioFisicoAbrirRequest, S['InventarioFisicoAbrirRequest']> = true
export const estoque_InventarioFisicoContagemRequest: Aceito<estoque.InventarioFisicoContagemRequest, S['InventarioFisicoContagemRequest']> = true
export const estoque_InventarioFisicoItemResponse: CamposExistem<estoque.InventarioFisicoItemResponse, S['InventarioFisicoItemResponse']> = true
export const estoque_InventarioFisicoResponse: CamposExistem<estoque.InventarioFisicoResponse, S['InventarioFisicoResponse']> = true
export const estoque_LoteRequest: Aceito<estoque.LoteRequest, S['LoteRequest']> = true
export const estoque_LoteResponse: CamposExistem<estoque.LoteResponse, S['LoteResponse']> = true
export const estoque_NumeroSerieRequest: Aceito<estoque.NumeroSerieRequest, S['NumeroSerieRequest']> = true
export const estoque_NumeroSerieResponse: CamposExistem<estoque.NumeroSerieResponse, S['NumeroSerieResponse']> = true
export const estoque_ProdutoKitComponenteRequest: Aceito<estoque.ProdutoKitComponenteRequest, S['ProdutoKitComponenteRequest']> = true
export const estoque_ProdutoKitComponenteResponse: CamposExistem<estoque.ProdutoKitComponenteResponse, S['ProdutoKitComponenteResponse']> = true
export const estoque_SaldoEstoqueResponse: CamposExistem<estoque.SaldoEstoqueResponse, S['SaldoEstoqueResponse']> = true
export const estoque_TransferenciaEstoqueRequest: Aceito<estoque.TransferenciaEstoqueRequest, S['TransferenciaEstoqueRequest']> = true
export const estoque_TransferenciaEstoqueResponse: CamposExistem<estoque.TransferenciaEstoqueResponse, S['TransferenciaEstoqueResponse']> = true
