package br.com.cactusdigital.erp.agentes.exception;

import br.com.cactusdigital.erp.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

/** Códigos de erro de negócio do agentes-service. */
public enum AgentesErrorCode implements ErrorCode {

    TOKEN_SEM_EMPRESA("O token não traz a empresa ativa", HttpStatus.UNPROCESSABLE_ENTITY),
    AGENTE_DESCONHECIDO("Agente desconhecido", HttpStatus.NOT_FOUND),
    SUGESTAO_NAO_ENCONTRADA("Sugestão de conciliação não encontrada", HttpStatus.NOT_FOUND),
    SUGESTAO_SITUACAO_INVALIDA("A sugestão já foi decidida", HttpStatus.UNPROCESSABLE_ENTITY),
    PRECO_SUGESTAO_NAO_ENCONTRADA("Sugestão de preço não encontrada", HttpStatus.NOT_FOUND),
    QUALIDADE_SUGESTAO_NAO_ENCONTRADA("Sugestão de qualidade de cadastro não encontrada", HttpStatus.NOT_FOUND),
    QUALIDADE_SEM_CORRECAO("Esta sugestão é só um alerta: não há correção automática para aplicar", HttpStatus.UNPROCESSABLE_ENTITY),
    PROPOSTA_NAO_ENCONTRADA("Proposta não encontrada", HttpStatus.NOT_FOUND),
    PROPOSTA_SITUACAO_INVALIDA("A proposta não está numa situação que permita esta ação", HttpStatus.UNPROCESSABLE_ENTITY),
    PROPOSTA_NAO_APLICAVEL("Esta proposta é só informativa, não há o que aplicar", HttpStatus.UNPROCESSABLE_ENTITY),
    IA_DESABILITADA("A IA não está habilitada para esta empresa", HttpStatus.UNPROCESSABLE_ENTITY),
    AGENTE_DESLIGADO("Este agente está desligado para a empresa", HttpStatus.UNPROCESSABLE_ENTITY),
    LIMITE_MENSAL_ATINGIDO("O limite mensal de tokens da empresa foi atingido", HttpStatus.UNPROCESSABLE_ENTITY),
    MODELO_INDISPONIVEL("O modelo de IA configurado não está disponível", HttpStatus.SERVICE_UNAVAILABLE),
    PERGUNTA_INVALIDA("Escreva a pergunta (até 1000 caracteres)", HttpStatus.BAD_REQUEST),
    BYOK_DESABILITADO("A chave própria de IA (BYOK) não está habilitada neste ambiente", HttpStatus.UNPROCESSABLE_ENTITY),
    CHAVE_OBRIGATORIA("Informe a chave do provedor", HttpStatus.BAD_REQUEST),
    CREDENCIAL_NAO_ENCONTRADA("Credencial de IA não encontrada", HttpStatus.NOT_FOUND),
    CREDENCIAL_JA_EXISTE("A empresa já tem uma credencial de IA: altere ou remova a atual", HttpStatus.CONFLICT),
    URL_PROVEDOR_INVALIDA("URL do provedor recusada: use https público e um host permitido", HttpStatus.UNPROCESSABLE_ENTITY),
    FALHA_APLICAR("Não foi possível aplicar a proposta no serviço de destino", HttpStatus.BAD_GATEWAY);

    private final String mensagemPadrao;
    private final HttpStatus httpStatusPadrao;

    AgentesErrorCode(String mensagemPadrao, HttpStatus httpStatusPadrao) {
        this.mensagemPadrao = mensagemPadrao;
        this.httpStatusPadrao = httpStatusPadrao;
    }

    @Override
    public String codigo() {
        return "AGENTES_" + name();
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
