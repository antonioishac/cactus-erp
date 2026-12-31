package br.com.cactusdigital.erp.os.exception;

import br.com.cactusdigital.erp.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * Catálogo de códigos de erro de negócio do {@code os-service}. Toda
 * {@link br.com.cactusdigital.erp.common.exception.BusinessException}/
 * {@link br.com.cactusdigital.erp.common.exception.ConflictException} lançada neste
 * módulo usa um código daqui — nunca uma string solta.
 */
public enum OsErrorCode implements ErrorCode {

    ITEM_PRODUTO_SEM_PRODUTO_ID("produtoId é obrigatório para item do tipo PRODUTO", HttpStatus.UNPROCESSABLE_ENTITY),
    ORCAMENTO_JA_APROVADO("O orçamento desta OS já está aprovado", HttpStatus.CONFLICT),
    ENCERRADA("Esta OS já foi encerrada", HttpStatus.CONFLICT),
    OPERACAO_EM_ANDAMENTO("Há um encerramento ou reabertura desta OS em andamento; aguarde e tente de novo",
            HttpStatus.CONFLICT),
    NAO_ENCERRADA("Só uma OS encerrada pode ser reaberta", HttpStatus.CONFLICT),
    DEPOSITO_OBRIGATORIO("Informe o depósito de onde saem as peças", HttpStatus.UNPROCESSABLE_ENTITY),
    DEPOSITO_DE_OUTRA_EMPRESA("O depósito não é da filial da OS", HttpStatus.UNPROCESSABLE_ENTITY),
    VALOR_MENOR_QUE_PARCELAS("O valor da OS não cobre um centavo por parcela", HttpStatus.UNPROCESSABLE_ENTITY),
    SALDO_INSUFICIENTE("Saldo insuficiente para baixar as peças da OS", HttpStatus.UNPROCESSABLE_ENTITY),
    TITULO_COM_BAIXA("O título desta OS já tem baixa ou foi renegociado: estorne no financeiro antes", HttpStatus.CONFLICT),
    FALHA_INTEGRACAO_ESTOQUE("Falha na integração com o estoque", HttpStatus.BAD_GATEWAY),
    FALHA_INTEGRACAO_FINANCEIRO("Falha na integração com o financeiro", HttpStatus.BAD_GATEWAY);

    private final String mensagemPadrao;
    private final HttpStatus httpStatusPadrao;

    OsErrorCode(String mensagemPadrao, HttpStatus httpStatusPadrao) {
        this.mensagemPadrao = mensagemPadrao;
        this.httpStatusPadrao = httpStatusPadrao;
    }

    @Override
    public String codigo() {
        return "OS_" + name();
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
