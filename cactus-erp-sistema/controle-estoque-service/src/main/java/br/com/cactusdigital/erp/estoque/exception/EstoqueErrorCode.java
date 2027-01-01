package br.com.cactusdigital.erp.estoque.exception;

import br.com.cactusdigital.erp.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * Catálogo de códigos de erro de negócio do {@code controle-estoque-service}. Toda
 * {@link br.com.cactusdigital.erp.common.exception.BusinessException}/
 * {@link br.com.cactusdigital.erp.common.exception.ConflictException} lançada neste
 * módulo usa um código daqui — nunca uma string solta.
 */
public enum EstoqueErrorCode implements ErrorCode {

    REQUISICAO_SITUACAO_INVALIDA("A requisição já foi atendida ou cancelada", HttpStatus.CONFLICT),
    PERIODO_FECHADO("O estoque desse período está fechado", HttpStatus.UNPROCESSABLE_ENTITY),
    FECHAMENTO_DATA_INVALIDA("Só é possível fechar até uma data anterior a hoje", HttpStatus.UNPROCESSABLE_ENTITY),
    DEPOSITO_CODIGO_DUPLICADO("Já existe um depósito com esse código nessa empresa", HttpStatus.CONFLICT),
    TRANSFERENCIA_ITEM_REPETIDO("O mesmo produto e lote aparece mais de uma vez na transferência", HttpStatus.UNPROCESSABLE_ENTITY),
    SALDO_INSUFICIENTE("Saldo insuficiente pra essa saída/ajuste — a operação deixaria o estoque negativo", HttpStatus.UNPROCESSABLE_ENTITY),
    AJUSTE_DIRECAO_OBRIGATORIA("Ajuste de estoque precisa informar a direção (acréscimo ou decréscimo)", HttpStatus.UNPROCESSABLE_ENTITY),
    APROVADOR_OBRIGATORIO("Ajuste/perda acima do limite configurado exige um aprovador", HttpStatus.UNPROCESSABLE_ENTITY),
    TRANSFERENCIA_DEPOSITO_IGUAL("Depósito de origem e destino não podem ser o mesmo", HttpStatus.UNPROCESSABLE_ENTITY),
    TRANSFERENCIA_SITUACAO_INVALIDA("A transferência não está numa situação válida para essa ação", HttpStatus.CONFLICT),
    INVENTARIO_SITUACAO_INVALIDA("O inventário não está numa situação válida para essa ação", HttpStatus.CONFLICT),
    INVENTARIO_ITEM_NAO_CONTADO("Não é possível finalizar o inventário com itens ainda não contados", HttpStatus.UNPROCESSABLE_ENTITY),
    INVENTARIO_JA_ABERTO("Há um inventário em aberto com esses produtos; finalize ou cancele antes", HttpStatus.CONFLICT),
    INVENTARIO_ITEM_REPETIDO("Essa linha (produto e lote) já está no inventário", HttpStatus.CONFLICT),
    INVENTARIO_SEM_PRODUTOS("Nenhum produto com saldo atende aos filtros da contagem", HttpStatus.UNPROCESSABLE_ENTITY),
    NUMERO_SERIE_JA_CADASTRADO("Esse número de série já está cadastrado para esse produto", HttpStatus.CONFLICT),
    LOTE_JA_CADASTRADO("Já existe um lote com esse código para esse produto", HttpStatus.CONFLICT),
    KIT_COMPONENTE_CIRCULAR("Um produto não pode ser componente de si mesmo", HttpStatus.UNPROCESSABLE_ENTITY),
    LOTE_OBRIGATORIO("Este produto tem controle de lote/validade: informe o lote na entrada", HttpStatus.UNPROCESSABLE_ENTITY),
    VALIDADE_OBRIGATORIA("Este produto tem controle de validade: o lote precisa ter data de validade", HttpStatus.UNPROCESSABLE_ENTITY),
    NUMERO_SERIE_OBRIGATORIO("Este produto tem controle de série: informe o número de série, um por lançamento", HttpStatus.UNPROCESSABLE_ENTITY),
    BLOQUEIO_QUANTIDADE_INVALIDA("Quantidade acima do que ainda está bloqueado", HttpStatus.UNPROCESSABLE_ENTITY),
    TRANSFERENCIA_RECEBIDA_A_MAIOR("Quantidade recebida maior que a enviada: receba a enviada e lance a sobra como ajuste", HttpStatus.UNPROCESSABLE_ENTITY),
    TRANSFERENCIA_DIVERGENCIA_SEM_MOTIVO("Informe o motivo da divergência", HttpStatus.UNPROCESSABLE_ENTITY),
    PONTO_REPOSICAO_INVALIDO("Informe ao menos um valor, com mínimo ≤ ponto de pedido ≤ máximo", HttpStatus.UNPROCESSABLE_ENTITY),
    CONSIGNACAO_QUANTIDADE_INVALIDA("Quantidade acima do pendente da consignação", HttpStatus.UNPROCESSABLE_ENTITY),
    ENDERECO_MOVIMENTACAO_INVALIDA("Origem e destino devem ser endereços diferentes do mesmo depósito", HttpStatus.UNPROCESSABLE_ENTITY),
    ENDERECO_DUPLICADO("Já existe esse endereço no depósito", HttpStatus.CONFLICT),
    ENDERECO_COM_SALDO("Endereço com saldo: retire os produtos ou inative", HttpStatus.UNPROCESSABLE_ENTITY),
    ENDERECO_INATIVO("Endereço inativo não recebe produtos", HttpStatus.UNPROCESSABLE_ENTITY),
    ENDERECO_CAPACIDADE_EXCEDIDA("Quantidade acima da capacidade do endereço", HttpStatus.UNPROCESSABLE_ENTITY),
    TRANSFORMACAO_PRODUTO_REPETIDO("Cada produto só pode aparecer uma vez, e o destino não pode ser a origem",
            HttpStatus.UNPROCESSABLE_ENTITY),
    TRANSFORMACAO_RATEIO_INVALIDO("Informe o percentual de custo em todos os itens, somando 100, ou em nenhum",
            HttpStatus.UNPROCESSABLE_ENTITY);

    private final String mensagemPadrao;
    private final HttpStatus httpStatusPadrao;

    EstoqueErrorCode(String mensagemPadrao, HttpStatus httpStatusPadrao) {
        this.mensagemPadrao = mensagemPadrao;
        this.httpStatusPadrao = httpStatusPadrao;
    }

    @Override
    public String codigo() {
        return "ESTOQUE_" + name();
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
