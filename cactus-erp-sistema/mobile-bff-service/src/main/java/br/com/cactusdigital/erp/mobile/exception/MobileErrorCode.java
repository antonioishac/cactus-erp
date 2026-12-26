package br.com.cactusdigital.erp.mobile.exception;

import br.com.cactusdigital.erp.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

/** Códigos de erro de negócio do mobile-bff-service. */
public enum MobileErrorCode implements ErrorCode {

    TOKEN_SEM_EMPRESA("O token não traz a empresa ativa", HttpStatus.UNPROCESSABLE_ENTITY),
    TOKEN_SEM_USUARIO("O token não traz o usuário", HttpStatus.UNPROCESSABLE_ENTITY),
    ALERTA_NAO_ENCONTRADO("Alerta não encontrado", HttpStatus.NOT_FOUND),
    TAREFA_NAO_ENCONTRADA("Tarefa não encontrada", HttpStatus.NOT_FOUND),
    TAREFA_ENCERRADA("A tarefa já foi concluída ou cancelada", HttpStatus.CONFLICT),
    TAREFA_CODIGO_DIVERGENTE("O código lido não é o do produto da tarefa", HttpStatus.UNPROCESSABLE_ENTITY),
    TAREFA_QUANTIDADE_OBRIGATORIA("Informe a quantidade contada", HttpStatus.UNPROCESSABLE_ENTITY),
    TAREFA_FOTO_INVALIDA("A foto precisa ser um JPEG válido", HttpStatus.UNPROCESSABLE_ENTITY);

    private final String mensagemPadrao;
    private final HttpStatus httpStatusPadrao;

    MobileErrorCode(String mensagemPadrao, HttpStatus httpStatusPadrao) {
        this.mensagemPadrao = mensagemPadrao;
        this.httpStatusPadrao = httpStatusPadrao;
    }

    @Override
    public String codigo() {
        return "MOBILE_" + name();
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
