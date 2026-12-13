// GERADO por scripts/gerar-contratos.py (cadastro-base) — não editar à mão.
// Verificação de contrato em compilação: tipos escritos à mão x OpenAPI do backend (cadastro-base.d.ts).
//  - Request: o que o frontend envia precisa ser aceito pelo backend.
//  - Response: todo campo que o frontend lê precisa existir na resposta (só presença do nome).
import type * as clientes from '@features/clientes/types'
import type * as colaboradores from '@features/colaboradores/types'
import type * as empresas from '@features/empresas/types'
import type * as fornecedores from '@features/fornecedores/types'
import type * as produtos from '@features/produtos/types'
import type * as tabelas_preco from '@features/tabelas-preco/types'
import type * as transportadoras from '@features/transportadoras/types'
import type * as tributacao from '@features/tributacao/types'
import type { components } from './cadastro-base'

type S = components['schemas']
type Aceito<Enviado, Esperado> = [Enviado] extends [Esperado] ? true : never
type CamposExistem<Manual, Gerado> = [keyof Manual] extends [keyof Gerado] ? true : never

export const clientes_ClienteRequest: Aceito<clientes.ClienteRequest, S['ClienteRequest']> = true
export const clientes_ClienteResponse: CamposExistem<clientes.ClienteResponse, S['ClienteResponse']> = true
export const colaboradores_CargoRequest: Aceito<colaboradores.CargoRequest, S['CargoRequest']> = true
export const colaboradores_CargoResponse: CamposExistem<colaboradores.CargoResponse, S['CargoResponse']> = true
export const colaboradores_ColaboradorRequest: Aceito<colaboradores.ColaboradorRequest, S['ColaboradorRequest']> = true
export const colaboradores_ColaboradorResponse: CamposExistem<colaboradores.ColaboradorResponse, S['ColaboradorResponse']> = true
export const colaboradores_SetorRequest: Aceito<colaboradores.SetorRequest, S['SetorRequest']> = true
export const colaboradores_SetorResponse: CamposExistem<colaboradores.SetorResponse, S['SetorResponse']> = true
export const empresas_ConfiguracaoOperacionalLojaRequest: Aceito<empresas.ConfiguracaoOperacionalLojaRequest, S['ConfiguracaoOperacionalLojaRequest']> = true
export const empresas_ConfiguracaoOperacionalLojaResponse: CamposExistem<empresas.ConfiguracaoOperacionalLojaResponse, S['ConfiguracaoOperacionalLojaResponse']> = true
export const empresas_ContadorRequest: Aceito<empresas.ContadorRequest, S['ContadorRequest']> = true
export const empresas_ContadorResponse: CamposExistem<empresas.ContadorResponse, S['ContadorResponse']> = true
export const empresas_EmpresaConfiguracaoFiscalRequest: Aceito<empresas.EmpresaConfiguracaoFiscalRequest, S['EmpresaConfiguracaoFiscalRequest']> = true
export const empresas_EmpresaConfiguracaoFiscalResponse: CamposExistem<empresas.EmpresaConfiguracaoFiscalResponse, S['EmpresaConfiguracaoFiscalResponse']> = true
export const empresas_EmpresaRegimeTributarioRequest: Aceito<empresas.EmpresaRegimeTributarioRequest, S['EmpresaRegimeTributarioRequest']> = true
export const empresas_EmpresaRegimeTributarioResponse: CamposExistem<empresas.EmpresaRegimeTributarioResponse, S['EmpresaRegimeTributarioResponse']> = true
export const empresas_EmpresaRequest: Aceito<empresas.EmpresaRequest, S['EmpresaRequest']> = true
export const empresas_EmpresaResponse: CamposExistem<empresas.EmpresaResponse, S['EmpresaResponse']> = true
export const fornecedores_FornecedorRequest: Aceito<fornecedores.FornecedorRequest, S['FornecedorRequest']> = true
export const fornecedores_FornecedorResponse: CamposExistem<fornecedores.FornecedorResponse, S['FornecedorResponse']> = true
export const produtos_CestResponse: CamposExistem<produtos.CestResponse, S['CestResponse']> = true
export const produtos_GrupoTributarioResponse: CamposExistem<produtos.GrupoTributarioResponse, S['GrupoTributarioResponse']> = true
export const produtos_NcmResponse: CamposExistem<produtos.NcmResponse, S['NcmResponse']> = true
export const produtos_OperacaoFiscalResponse: CamposExistem<produtos.OperacaoFiscalResponse, S['OperacaoFiscalResponse']> = true
export const produtos_ProdutoGrupoRequest: Aceito<produtos.ProdutoGrupoRequest, S['ProdutoGrupoRequest']> = true
export const produtos_ProdutoGrupoResponse: CamposExistem<produtos.ProdutoGrupoResponse, S['ProdutoGrupoResponse']> = true
export const produtos_ProdutoMarcaRequest: Aceito<produtos.ProdutoMarcaRequest, S['ProdutoMarcaRequest']> = true
export const produtos_ProdutoMarcaResponse: CamposExistem<produtos.ProdutoMarcaResponse, S['ProdutoMarcaResponse']> = true
export const produtos_ProdutoRequest: Aceito<produtos.ProdutoRequest, S['ProdutoRequest']> = true
export const produtos_ProdutoResponse: CamposExistem<produtos.ProdutoResponse, S['ProdutoResponse']> = true
export const produtos_ProdutoSubgrupoRequest: Aceito<produtos.ProdutoSubgrupoRequest, S['ProdutoSubgrupoRequest']> = true
export const produtos_ProdutoSubgrupoResponse: CamposExistem<produtos.ProdutoSubgrupoResponse, S['ProdutoSubgrupoResponse']> = true
export const produtos_ProdutoTipoRequest: Aceito<produtos.ProdutoTipoRequest, S['ProdutoTipoRequest']> = true
export const produtos_ProdutoTipoResponse: CamposExistem<produtos.ProdutoTipoResponse, S['ProdutoTipoResponse']> = true
export const produtos_ProdutoUnidadeRequest: Aceito<produtos.ProdutoUnidadeRequest, S['ProdutoUnidadeRequest']> = true
export const produtos_ProdutoUnidadeResponse: CamposExistem<produtos.ProdutoUnidadeResponse, S['ProdutoUnidadeResponse']> = true
export const produtos_RecalcularTributacaoPadraoRequest: Aceito<produtos.RecalcularTributacaoPadraoRequest, S['RecalcularTributacaoPadraoRequest']> = true
export const tabelas_preco_TabelaPrecoRequest: Aceito<tabelas_preco.TabelaPrecoRequest, S['TabelaPrecoRequest']> = true
export const tabelas_preco_TabelaPrecoResponse: CamposExistem<tabelas_preco.TabelaPrecoResponse, S['TabelaPrecoResponse']> = true
export const transportadoras_TransportadoraRequest: Aceito<transportadoras.TransportadoraRequest, S['TransportadoraRequest']> = true
export const transportadoras_TransportadoraResponse: CamposExistem<transportadoras.TransportadoraResponse, S['TransportadoraResponse']> = true
export const tributacao_CfopResponse: CamposExistem<tributacao.CfopResponse, S['CfopResponse']> = true
export const tributacao_ClassificacaoTributariaIbsCbsResponse: CamposExistem<tributacao.ClassificacaoTributariaIbsCbsResponse, S['ClassificacaoTributariaIbsCbsResponse']> = true
export const tributacao_ConfiguracaoTributariaRequest: Aceito<tributacao.ConfiguracaoTributariaRequest, S['ConfiguracaoTributariaRequest']> = true
export const tributacao_ConfiguracaoTributariaResponse: CamposExistem<tributacao.ConfiguracaoTributariaResponse, S['ConfiguracaoTributariaResponse']> = true
export const tributacao_GrupoTributarioRequest: Aceito<tributacao.GrupoTributarioRequest, S['GrupoTributarioRequest']> = true
export const tributacao_GrupoTributarioResponse: CamposExistem<tributacao.GrupoTributarioResponse, S['GrupoTributarioResponse']> = true
export const tributacao_IbsCbsConfiguracaoRequest: Aceito<tributacao.IbsCbsConfiguracaoRequest, S['IbsCbsConfiguracaoRequest']> = true
export const tributacao_IbsCbsConfiguracaoResponse: CamposExistem<tributacao.IbsCbsConfiguracaoResponse, S['IbsCbsConfiguracaoResponse']> = true
export const tributacao_OperacaoFiscalRequest: Aceito<tributacao.OperacaoFiscalRequest, S['OperacaoFiscalRequest']> = true
export const tributacao_OperacaoFiscalResponse: CamposExistem<tributacao.OperacaoFiscalResponse, S['OperacaoFiscalResponse']> = true
