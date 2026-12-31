package br.com.cactusdigital.erp.producao.exception;

import br.com.cactusdigital.erp.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum ProducaoErrorCode implements ErrorCode {

    FICHA_CICLO("A ficha criaria um ciclo: o produto acabaria sendo insumo dele mesmo", HttpStatus.UNPROCESSABLE_ENTITY),
    FICHA_PRODUTO_IMUTAVEL("Empresa e produto da ficha não podem mudar: crie outra ficha", HttpStatus.UNPROCESSABLE_ENTITY),
    FICHA_VIGENCIA_INVALIDA("O fim da vigência não pode ser anterior ao início", HttpStatus.UNPROCESSABLE_ENTITY),
    PRODUTO_NAO_ENCONTRADO("Produto não encontrado no cadastro", HttpStatus.UNPROCESSABLE_ENTITY),
    PRODUTO_SEM_UNIDADE("O produto não tem unidade de medida no cadastro", HttpStatus.UNPROCESSABLE_ENTITY),
    UNIDADE_SEM_CONVERSAO("Informe o fator de conversão entre a unidade da ficha e a unidade de estoque do insumo",
            HttpStatus.UNPROCESSABLE_ENTITY),
    UNIDADE_FATOR_INCOMPATIVEL("O fator informado contradiz a conversão padrão entre as unidades", HttpStatus.UNPROCESSABLE_ENTITY),
    PERFIL_SOMA_INVALIDA("A soma de impostos, taxas, despesas e lucro precisa ser menor que 100%",
            HttpStatus.UNPROCESSABLE_ENTITY),
    PERFIL_NOME_DUPLICADO("Já existe um perfil de preço com esse nome nessa empresa", HttpStatus.CONFLICT),
    CENTRO_NOME_DUPLICADO("Já existe um centro de trabalho com esse nome nessa empresa", HttpStatus.CONFLICT),
    CENTRO_CUSTO_INVALIDO("Máquina e indiretos não podem passar do custo total por hora", HttpStatus.UNPROCESSABLE_ENTITY),
    DEPOSITO_INVALIDO("Depósito não encontrado ou de outra empresa", HttpStatus.UNPROCESSABLE_ENTITY),
    FICHA_NAO_PRODUZIVEL("A ficha precisa estar ativa, vigente e ser do tipo produção", HttpStatus.UNPROCESSABLE_ENTITY),
    ORDEM_SITUACAO_INVALIDA("A situação da ordem não permite esta operação", HttpStatus.UNPROCESSABLE_ENTITY),
    ORDEM_TRANSICAO_EM_ANDAMENTO("Há uma liberação, conclusão ou cancelamento desta ordem em andamento; tente de novo",
            HttpStatus.CONFLICT),
    ORDEM_COM_APONTAMENTO("A ordem tem apontamentos ativos: estorne-os antes", HttpStatus.UNPROCESSABLE_ENTITY),
    APONTAMENTO_PENDENTE("Há um lançamento interrompido nesta ordem: reprocesse-o antes", HttpStatus.CONFLICT),
    APONTAMENTO_INVALIDO("Informe quantidade boa ou refugo (refugo exige motivo)", HttpStatus.UNPROCESSABLE_ENTITY),
    COPRODUTO_INVALIDO("Coprodutos exigem quantidade boa, produtos distintos do da ordem e rateio abaixo de 100%",
            HttpStatus.UNPROCESSABLE_ENTITY),
    ESTORNO_INCOMPLETO("Estorno incompleto: reprocesse o apontamento", HttpStatus.CONFLICT),
    BLOCO_K_PERIODO_INVALIDO("Informe um período de até 31 dias, com início não posterior ao fim",
            HttpStatus.UNPROCESSABLE_ENTITY),
    REMESSA_DATA_INVALIDA("Prazo ou retorno não podem ser anteriores à remessa", HttpStatus.UNPROCESSABLE_ENTITY),
    REMESSA_RETORNO_EXCEDE_SALDO("O retorno é maior que o saldo em poder do terceiro", HttpStatus.UNPROCESSABLE_ENTITY),
    REMESSA_COM_RETORNO("A remessa já tem retorno e não pode ser excluída", HttpStatus.UNPROCESSABLE_ENTITY),
    ESTOQUE_RECUSOU("O estoque recusou o lançamento", HttpStatus.UNPROCESSABLE_ENTITY),
    INTEGRACAO_INDISPONIVEL("Não foi possível consultar o cadastro ou o estoque agora. Tente novamente",
            HttpStatus.SERVICE_UNAVAILABLE);

    private final String mensagemPadrao;
    private final HttpStatus httpStatusPadrao;

    ProducaoErrorCode(String mensagemPadrao, HttpStatus httpStatusPadrao) {
        this.mensagemPadrao = mensagemPadrao;
        this.httpStatusPadrao = httpStatusPadrao;
    }

    @Override
    public String codigo() {
        return "PRODUCAO_" + name();
    }

    @Override
    public String mensagemPadrao() {
        return mensagemPadrao;
    }

    @Override
    public HttpStatus httpStatusPadrao() {
        return httpStatusPadrao;
    }
}
