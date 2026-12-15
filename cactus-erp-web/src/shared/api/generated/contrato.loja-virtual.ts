// GERADO por scripts/gerar-contratos.py (loja-virtual) — não editar à mão.
// Verificação de contrato em compilação: tipos escritos à mão x OpenAPI do backend (loja-virtual.d.ts).
//  - Request: o que o frontend envia precisa ser aceito pelo backend.
//  - Response: todo campo que o frontend lê precisa existir na resposta (só presença do nome).
import type * as loja_virtual from '@features/loja-virtual/types'
import type { components } from './loja-virtual'

type S = components['schemas']
type Aceito<Enviado, Esperado> = [Enviado] extends [Esperado] ? true : never
type CamposExistem<Manual, Gerado> = [keyof Manual] extends [keyof Gerado] ? true : never

export const loja_virtual_AnalyticsLojaResponse: CamposExistem<loja_virtual.AnalyticsLojaResponse, S['AnalyticsLojaResponse']> = true
export const loja_virtual_AtributoCategoriaOpcaoRequest: Aceito<loja_virtual.AtributoCategoriaOpcaoRequest, S['AtributoCategoriaOpcaoRequest']> = true
export const loja_virtual_AtributoCategoriaOpcaoResponse: CamposExistem<loja_virtual.AtributoCategoriaOpcaoResponse, S['AtributoCategoriaOpcaoResponse']> = true
export const loja_virtual_AtributoCategoriaRequest: Aceito<loja_virtual.AtributoCategoriaRequest, S['AtributoCategoriaRequest']> = true
export const loja_virtual_AtributoCategoriaResponse: CamposExistem<loja_virtual.AtributoCategoriaResponse, S['AtributoCategoriaResponse']> = true
export const loja_virtual_AvaliacaoResponse: CamposExistem<loja_virtual.AvaliacaoResponse, S['AvaliacaoResponse']> = true
export const loja_virtual_CancelarPedidoRequest: Aceito<loja_virtual.CancelarPedidoRequest, S['CancelarPedidoRequest']> = true
export const loja_virtual_CategoriaLojaRequest: Aceito<loja_virtual.CategoriaLojaRequest, S['CategoriaLojaRequest']> = true
export const loja_virtual_CategoriaLojaResponse: CamposExistem<loja_virtual.CategoriaLojaResponse, S['CategoriaLojaResponse']> = true
export const loja_virtual_ConcluirDevolucaoRequest: Aceito<loja_virtual.ConcluirDevolucaoRequest, S['ConcluirDevolucaoRequest']> = true
export const loja_virtual_CupomRequest: Aceito<loja_virtual.CupomRequest, S['CupomRequest']> = true
export const loja_virtual_CupomResponse: CamposExistem<loja_virtual.CupomResponse, S['CupomResponse']> = true
export const loja_virtual_DevolucaoResponse: CamposExistem<loja_virtual.DevolucaoResponse, S['DevolucaoResponse']> = true
export const loja_virtual_EnvioPedidoRequest: Aceito<loja_virtual.EnvioPedidoRequest, S['EnvioPedidoRequest']> = true
export const loja_virtual_GerarMensalidadesResponse: CamposExistem<loja_virtual.GerarMensalidadesResponse, S['GerarMensalidadesResponse']> = true
export const loja_virtual_ImagemProdutoResponse: CamposExistem<loja_virtual.ImagemProdutoResponse, S['ImagemProdutoResponse']> = true
export const loja_virtual_ImportarProdutosResponse: CamposExistem<loja_virtual.ImportarProdutosResponse, S['ImportarProdutosResponse']> = true
export const loja_virtual_ItemPedidoResponse: CamposExistem<loja_virtual.ItemPedidoResponse, S['ItemPedidoResponse']> = true
export const loja_virtual_LojaRequest: Aceito<loja_virtual.LojaRequest, S['LojaRequest']> = true
export const loja_virtual_LojaResponse: CamposExistem<loja_virtual.LojaResponse, S['LojaResponse']> = true
export const loja_virtual_MensalidadeResponse: CamposExistem<loja_virtual.MensalidadeResponse, S['MensalidadeResponse']> = true
export const loja_virtual_ModerarAvaliacaoRequest: Aceito<loja_virtual.ModerarAvaliacaoRequest, S['ModerarAvaliacaoRequest']> = true
export const loja_virtual_PedidoResponse: CamposExistem<loja_virtual.PedidoResponse, S['PedidoResponse']> = true
export const loja_virtual_ProdutoLojaRequest: Aceito<loja_virtual.ProdutoLojaRequest, S['ProdutoLojaRequest']> = true
export const loja_virtual_ProdutoLojaResponse: CamposExistem<loja_virtual.ProdutoLojaResponse, S['ProdutoLojaResponse']> = true
export const loja_virtual_RespostaDevolucaoRequest: Aceito<loja_virtual.RespostaDevolucaoRequest, S['RespostaDevolucaoRequest']> = true
export const loja_virtual_SituacaoErpResponse: CamposExistem<loja_virtual.SituacaoErpResponse, S['SituacaoErpResponse']> = true
export const loja_virtual_UsoPlanoResponse: CamposExistem<loja_virtual.UsoPlanoResponse, S['UsoPlanoResponse']> = true
export const loja_virtual_ValorAtributoRequest: Aceito<loja_virtual.ValorAtributoRequest, S['ValorAtributoRequest']> = true
export const loja_virtual_ValorAtributoResponse: CamposExistem<loja_virtual.ValorAtributoResponse, S['ValorAtributoResponse']> = true
export const loja_virtual_VarianteProdutoLojaRequest: Aceito<loja_virtual.VarianteProdutoLojaRequest, S['VarianteProdutoLojaRequest']> = true
export const loja_virtual_VarianteProdutoLojaResponse: CamposExistem<loja_virtual.VarianteProdutoLojaResponse, S['VarianteProdutoLojaResponse']> = true
export const loja_virtual_VinculoClienteRequest: Aceito<loja_virtual.VinculoClienteRequest, S['VinculoClienteRequest']> = true
export const loja_virtual_VinculoDepositoRequest: Aceito<loja_virtual.VinculoDepositoRequest, S['VinculoDepositoRequest']> = true
export const loja_virtual_VinculoProdutoRequest: Aceito<loja_virtual.VinculoProdutoRequest, S['VinculoProdutoRequest']> = true
