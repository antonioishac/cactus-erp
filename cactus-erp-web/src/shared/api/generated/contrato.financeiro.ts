// Verificação de contrato em tempo de compilação entre os tipos escritos à mão (features/financeiro/types.ts)
// e o OpenAPI do backend (financeiro.d.ts, gerado por `npm run gen:api financeiro`).
//  - Request: o que o frontend envia precisa ser aceito pelo backend (manual atribuível ao gerado).
//  - Response: todo campo que o frontend lê precisa existir na resposta do backend (só presença do nome: o springdoc
//    não marca campos de resposta como obrigatórios, então comparar nulidade geraria falso positivo).
// Se o backend mudar um campo, `tsc -b` falha aqui apontando o tipo.
import type * as M from '@features/financeiro/types'
import type { components } from './financeiro'

type S = components['schemas']
type Aceito<Enviado, Esperado> = [Enviado] extends [Esperado] ? true : never
type CamposExistem<Manual, Gerado> = [keyof Manual] extends [keyof Gerado] ? true : never

export const requestAplicacaoFinanceiraRequest: Aceito<M.AplicacaoFinanceiraRequest, S['AplicacaoFinanceiraRequest']> = true
export const requestAtualizarClassificacaoTituloRequest: Aceito<M.AtualizarClassificacaoTituloRequest, S['AtualizarClassificacaoTituloRequest']> = true
export const requestBaixaRecebivelRequest: Aceito<M.BaixaRecebivelRequest, S['BaixaRecebivelRequest']> = true
export const requestBaixaRequest: Aceito<M.BaixaRequest, S['BaixaRequest']> = true
export const requestCancelarChequeEmitidoRequest: Aceito<M.CancelarChequeEmitidoRequest, S['CancelarChequeEmitidoRequest']> = true
export const requestCancelarTituloRequest: Aceito<M.CancelarTituloRequest, S['CancelarTituloRequest']> = true
export const requestChequeEmitidoRequest: Aceito<M.ChequeEmitidoRequest, S['ChequeEmitidoRequest']> = true
export const requestChequeRecebidoRequest: Aceito<M.ChequeRecebidoRequest, S['ChequeRecebidoRequest']> = true
export const requestCompensarChequeEmitidoRequest: Aceito<M.CompensarChequeEmitidoRequest, S['CompensarChequeEmitidoRequest']> = true
export const requestCompensarChequeRecebidoRequest: Aceito<M.CompensarChequeRecebidoRequest, S['CompensarChequeRecebidoRequest']> = true
export const requestConciliacaoRecebivelRequest: Aceito<M.ConciliacaoRecebivelRequest, S['ConciliacaoRecebivelRequest']> = true
export const requestConciliarManualRequest: Aceito<M.ConciliarManualRequest, S['ConciliarManualRequest']> = true
export const requestConfiguracaoFinanceiroEmpresaRequest: Aceito<M.ConfiguracaoFinanceiroEmpresaRequest, S['ConfiguracaoFinanceiroEmpresaRequest']> = true
export const requestContaBancariaRequest: Aceito<M.ContaBancariaRequest, S['ContaBancariaRequest']> = true
export const requestContaPagarRequest: Aceito<M.ContaPagarRequest, S['ContaPagarRequest']> = true
export const requestContaReceberRequest: Aceito<M.ContaReceberRequest, S['ContaReceberRequest']> = true
export const requestDepositarChequeRecebidoRequest: Aceito<M.DepositarChequeRecebidoRequest, S['DepositarChequeRecebidoRequest']> = true
export const requestDescontarChequeRecebidoRequest: Aceito<M.DescontarChequeRecebidoRequest, S['DescontarChequeRecebidoRequest']> = true
export const requestDevolverChequeRequest: Aceito<M.DevolverChequeRequest, S['DevolverChequeRequest']> = true
export const requestEstornarBaixaRequest: Aceito<M.EstornarBaixaRequest, S['EstornarBaixaRequest']> = true
export const requestGerarAjusteConciliacaoRequest: Aceito<M.GerarAjusteConciliacaoRequest, S['GerarAjusteConciliacaoRequest']> = true
export const requestGerarContaPagarParceladaRequest: Aceito<M.GerarContaPagarParceladaRequest, S['GerarContaPagarParceladaRequest']> = true
export const requestGerarContaReceberParceladaRequest: Aceito<M.GerarContaReceberParceladaRequest, S['GerarContaReceberParceladaRequest']> = true
export const requestGerarRemessaRequest: Aceito<M.GerarRemessaRequest, S['GerarRemessaRequest']> = true
export const requestItemRemessaRequest: Aceito<M.ItemRemessaRequest, S['ItemRemessaRequest']> = true
export const requestMovimentoCaixaBancoRequest: Aceito<M.MovimentoCaixaBancoRequest, S['MovimentoCaixaBancoRequest']> = true
export const requestNaturezaFinanceiraRequest: Aceito<M.NaturezaFinanceiraRequest, S['NaturezaFinanceiraRequest']> = true
export const requestNovaParcelaRenegociacaoRequest: Aceito<M.NovaParcelaRenegociacaoRequest, S['NovaParcelaRenegociacaoRequest']> = true
export const requestRenegociarTituloRequest: Aceito<M.RenegociarTituloRequest, S['RenegociarTituloRequest']> = true
export const requestResgatarAplicacaoRequest: Aceito<M.ResgatarAplicacaoRequest, S['ResgatarAplicacaoRequest']> = true
export const requestTaxaAdquirenciaRequest: Aceito<M.TaxaAdquirenciaRequest, S['TaxaAdquirenciaRequest']> = true
export const requestTipoDocumentoFinanceiroRequest: Aceito<M.TipoDocumentoFinanceiroRequest, S['TipoDocumentoFinanceiroRequest']> = true
export const requestTransferenciaBancariaRequest: Aceito<M.TransferenciaBancariaRequest, S['TransferenciaBancariaRequest']> = true

export const responseAplicacaoFinanceiraResponse: CamposExistem<M.AplicacaoFinanceiraResponse, S['AplicacaoFinanceiraResponse']> = true
export const responseBaixaResponse: CamposExistem<M.BaixaResponse, S['BaixaResponse']> = true
export const responseBancoResponse: CamposExistem<M.BancoResponse, S['BancoResponse']> = true
export const responseChequeEmitidoResponse: CamposExistem<M.ChequeEmitidoResponse, S['ChequeEmitidoResponse']> = true
export const responseChequeRecebidoResponse: CamposExistem<M.ChequeRecebidoResponse, S['ChequeRecebidoResponse']> = true
export const responseConciliarAutomaticoResponse: CamposExistem<M.ConciliarAutomaticoResponse, S['ConciliarAutomaticoResponse']> = true
export const responseConfiguracaoFinanceiroEmpresaResponse: CamposExistem<M.ConfiguracaoFinanceiroEmpresaResponse, S['ConfiguracaoFinanceiroEmpresaResponse']> = true
export const responseContaBancariaResponse: CamposExistem<M.ContaBancariaResponse, S['ContaBancariaResponse']> = true
export const responseContaPagarResponse: CamposExistem<M.ContaPagarResponse, S['ContaPagarResponse']> = true
export const responseContaReceberResponse: CamposExistem<M.ContaReceberResponse, S['ContaReceberResponse']> = true
export const responseExtratoBancarioImportacaoResponse: CamposExistem<M.ExtratoBancarioImportacaoResponse, S['ExtratoBancarioImportacaoResponse']> = true
export const responseExtratoBancarioItemResponse: CamposExistem<M.ExtratoBancarioItemResponse, S['ExtratoBancarioItemResponse']> = true
export const responseFluxoCaixaPeriodoResponse: CamposExistem<M.FluxoCaixaPeriodoResponse, S['FluxoCaixaPeriodoResponse']> = true
export const responseMovimentoCaixaBancoResponse: CamposExistem<M.MovimentoCaixaBancoResponse, S['MovimentoCaixaBancoResponse']> = true
export const responseNaturezaFinanceiraResponse: CamposExistem<M.NaturezaFinanceiraResponse, S['NaturezaFinanceiraResponse']> = true
export const responsePendenciasConciliacaoResponse: CamposExistem<M.PendenciasConciliacaoResponse, S['PendenciasConciliacaoResponse']> = true
export const responsePosicaoCaixaResponse: CamposExistem<M.PosicaoCaixaResponse, S['PosicaoCaixaResponse']> = true
export const responsePosicaoCaixaTipoResponse: CamposExistem<M.PosicaoCaixaTipoResponse, S['PosicaoCaixaTipoResponse']> = true
export const responseRecebivelCartaoResponse: CamposExistem<M.RecebivelCartaoResponse, S['RecebivelCartaoResponse']> = true
export const responseRemessaBancariaItemResponse: CamposExistem<M.RemessaBancariaItemResponse, S['RemessaBancariaItemResponse']> = true
export const responseRemessaBancariaResponse: CamposExistem<M.RemessaBancariaResponse, S['RemessaBancariaResponse']> = true
export const responseRetornoBancarioItemResponse: CamposExistem<M.RetornoBancarioItemResponse, S['RetornoBancarioItemResponse']> = true
export const responseRetornoBancarioResponse: CamposExistem<M.RetornoBancarioResponse, S['RetornoBancarioResponse']> = true
export const responseTaxaAdquirenciaResponse: CamposExistem<M.TaxaAdquirenciaResponse, S['TaxaAdquirenciaResponse']> = true
export const responseTipoDocumentoFinanceiroResponse: CamposExistem<M.TipoDocumentoFinanceiroResponse, S['TipoDocumentoFinanceiroResponse']> = true
export const responseTituloEmAbertoResponse: CamposExistem<M.TituloEmAbertoResponse, S['TituloEmAbertoResponse']> = true
export const responseTransferenciaBancariaResponse: CamposExistem<M.TransferenciaBancariaResponse, S['TransferenciaBancariaResponse']> = true
