package br.com.cactusdigital.erp.compras.exception;

import br.com.cactusdigital.erp.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * Catálogo de códigos de erro de negócio do {@code gestao-compras-service}. Toda
 * {@link br.com.cactusdigital.erp.common.exception.BusinessException}/
 * {@link br.com.cactusdigital.erp.common.exception.ConflictException} lançada neste
 * módulo usa um código daqui — nunca uma string solta.
 */
public enum ComprasErrorCode implements ErrorCode {

    REQUISICAO_SITUACAO_INVALIDA("A requisição não está numa situação válida para essa ação", HttpStatus.CONFLICT),
    COTACAO_SITUACAO_INVALIDA("A cotação não está numa situação válida para essa ação", HttpStatus.CONFLICT),
    COTACAO_SEM_ITENS("O fornecedor não tem itens cotados — não é possível gerar pedido", HttpStatus.UNPROCESSABLE_ENTITY),
    PEDIDO_SITUACAO_INVALIDA("O pedido não está numa situação válida para essa ação", HttpStatus.CONFLICT),
    PEDIDO_EXIGE_OUTRO_APROVADOR("Este valor exige dois aprovadores diferentes", HttpStatus.CONFLICT),
    RECEBIMENTO_EM_ANDAMENTO("Há um recebimento deste pedido em processamento; tente novamente em instantes", HttpStatus.CONFLICT),
    DEVOLUCAO_EM_ANDAMENTO("Esta devolução está em processamento; tente novamente em instantes", HttpStatus.CONFLICT),
    PRODUTO_INEXISTENTE("Produto não encontrado no cadastro (pode ter sido excluído)", HttpStatus.UNPROCESSABLE_ENTITY),
    PEDIDO_SEM_ITENS("O pedido não tem itens — não é possível enviar", HttpStatus.UNPROCESSABLE_ENTITY),
    PEDIDO_ITEM_APENAS_EM_RASCUNHO("Só é possível adicionar/remover item de pedido em RASCUNHO", HttpStatus.CONFLICT),
    RECEBIMENTO_QUANTIDADE_EXCEDE_PEDIDO("A quantidade recebida excede a quantidade pendente do item", HttpStatus.UNPROCESSABLE_ENTITY),
    DEVOLUCAO_PEDIDO_NAO_FECHADO("Encerre o saldo do pedido antes de devolver (o contas a pagar ainda não foi gerado)", HttpStatus.CONFLICT),
    DEVOLUCAO_QUANTIDADE_EXCEDE_RECEBIDO("A quantidade excede o que foi recebido e ainda não devolvido", HttpStatus.UNPROCESSABLE_ENTITY),
    DEVOLUCAO_DEPOSITO_INVALIDO("Depósito inexistente ou de outra empresa", HttpStatus.UNPROCESSABLE_ENTITY),
    NFE_XML_INVALIDO("XML de NF-e inválido", HttpStatus.UNPROCESSABLE_ENTITY),
    NFE_LOTE_OBRIGATORIO("Informe o lote do item antes de confirmar", HttpStatus.UNPROCESSABLE_ENTITY),
    NFE_LOTE_INVALIDO("Lotes inválidos", HttpStatus.UNPROCESSABLE_ENTITY),
    NFE_NAO_AUTORIZADA("A nota não está autorizada na SEFAZ (cancelada, denegada ou sem protocolo)", HttpStatus.UNPROCESSABLE_ENTITY),
    NFE_DESTINATARIO_DIVERGENTE("A nota não foi emitida para esta empresa", HttpStatus.UNPROCESSABLE_ENTITY),
    NFE_JA_IMPORTADA("Esta NF-e já deu entrada", HttpStatus.CONFLICT),
    NFE_SITUACAO_INVALIDA("A importação não está numa situação válida para essa ação", HttpStatus.CONFLICT),
    NFE_FORNECEDOR_NAO_CADASTRADO("Cadastre o fornecedor emitente antes de continuar", HttpStatus.UNPROCESSABLE_ENTITY),
    NFE_ITEM_SEM_VINCULO("Há itens sem produto vinculado", HttpStatus.UNPROCESSABLE_ENTITY),
    NFE_PEDIDO_INCOMPATIVEL("O pedido não pode receber esta nota", HttpStatus.UNPROCESSABLE_ENTITY),
    NFE_DIVERGENCIA_NAO_ACEITA("A nota diverge do pedido; confira e aceite as divergências", HttpStatus.UNPROCESSABLE_ENTITY),
    NFE_DEPOSITO_INVALIDO("Depósito inexistente ou de outra empresa", HttpStatus.UNPROCESSABLE_ENTITY),
    PEDIDO_RECEBIDO_POR_NFE("Este pedido é recebido pelo XML da NF-e", HttpStatus.CONFLICT),
    FORNECEDOR_JA_COTADO("Este fornecedor já está nesta cotação", HttpStatus.CONFLICT),
    CADASTRO_INVALIDO("Cadastro inexistente ou inativo", HttpStatus.UNPROCESSABLE_ENTITY),
    EMAIL_NAO_CONFIGURADO("Envio de e-mail não configurado neste servidor: baixe o PDF e envie pelo seu e-mail", HttpStatus.UNPROCESSABLE_ENTITY),
    EMAIL_SEM_DESTINATARIO("O fornecedor não tem e-mail no cadastro: informe o destinatário", HttpStatus.UNPROCESSABLE_ENTITY),
    EMAIL_FALHOU("Não foi possível enviar o e-mail", HttpStatus.BAD_GATEWAY),
    OPERACAO_RECUSADA("Operação recusada", HttpStatus.UNPROCESSABLE_ENTITY),
    FALHA_INTEGRACAO_CADASTRO("Falha ao consultar o cadastro-base-service", HttpStatus.BAD_GATEWAY),
    FALHA_INTEGRACAO_FISCAL("Falha ao consultar o fiscal-service", HttpStatus.BAD_GATEWAY),
    FALHA_INTEGRACAO_ESTOQUE("Falha ao registrar a entrada de estoque no controle-estoque-service", HttpStatus.BAD_GATEWAY),
    FALHA_INTEGRACAO_FINANCEIRO("Falha ao gerar contas a pagar no financeiro-service", HttpStatus.BAD_GATEWAY);

    private final String mensagemPadrao;
    private final HttpStatus httpStatusPadrao;

    ComprasErrorCode(String mensagemPadrao, HttpStatus httpStatusPadrao) {
        this.mensagemPadrao = mensagemPadrao;
        this.httpStatusPadrao = httpStatusPadrao;
    }

    @Override
    public String codigo() {
        return "COMPRAS_" + name();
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
