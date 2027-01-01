package br.com.cactusdigital.erp.loja.exception;

import br.com.cactusdigital.erp.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * Catálogo de códigos de erro de negócio do {@code loja-virtual-service}. Toda
 * {@link br.com.cactusdigital.erp.common.exception.BusinessException}/
 * {@link br.com.cactusdigital.erp.common.exception.ConflictException} lançada neste
 * módulo usa um código daqui — nunca uma string solta.
 */
public enum LojaVirtualErrorCode implements ErrorCode {

    CAMPANHA_INVALIDA("Confira o segmento e o destino; só campanha agendada pode ser cancelada", HttpStatus.UNPROCESSABLE_ENTITY),
    PERIODO_INVALIDO("Período inválido: a data final não pode ser anterior à inicial nem passar de 366 dias", HttpStatus.UNPROCESSABLE_ENTITY),
    CATEGORIA_EXIGE_ATRIBUTOS("Esta categoria exige atributos por variante: cadastre o produto manualmente ou escolha outra categoria", HttpStatus.UNPROCESSABLE_ENTITY),
    SUBDOMINIO_JA_UTILIZADO("Este subdomínio já está em uso por outra loja", HttpStatus.CONFLICT),
    SKU_JA_UTILIZADO("Este SKU já está em uso por outra variante desta loja", HttpStatus.CONFLICT),
    ATRIBUTO_CATEGORIA_DIVERGENTE("O atributo informado não pertence à categoria do produto", HttpStatus.UNPROCESSABLE_ENTITY),
    ATRIBUTO_NAO_GERA_VARIACAO("O atributo informado é só informativo (geraVariacao=false) — não pode compor uma variante", HttpStatus.UNPROCESSABLE_ENTITY),
    ATRIBUTO_OBRIGATORIO_AUSENTE("Um atributo obrigatório da categoria não foi informado na variante", HttpStatus.UNPROCESSABLE_ENTITY),
    OPCAO_INVALIDA_PARA_ATRIBUTO_LISTA("O valor informado não é uma opção válida para este atributo do tipo LISTA", HttpStatus.UNPROCESSABLE_ENTITY),
    CARRINHO_JA_FINALIZADO("Este carrinho já foi finalizado — não é possível alterar itens", HttpStatus.CONFLICT),
    OPCAO_INVALIDA("Opção inexistente, indisponível ou repetida para este produto", HttpStatus.UNPROCESSABLE_ENTITY),
    OPCAO_QUANTIDADE("Confira as opções obrigatórias e o limite de escolhas de cada grupo", HttpStatus.UNPROCESSABLE_ENTITY),
    GRUPO_OPCAO_INVALIDO("Grupo de opções inválido: o mínimo não pode passar do máximo nem das opções ativas", HttpStatus.UNPROCESSABLE_ENTITY),
    HORARIO_INVALIDO("Informe dia (1 a 7), abertura e fechamento em cada turno", HttpStatus.UNPROCESSABLE_ENTITY),
    LOJA_FECHADA("A loja está fechada no momento e não aceita pedidos", HttpStatus.UNPROCESSABLE_ENTITY),
    PEDIDO_ABAIXO_MINIMO("O valor dos itens está abaixo do pedido mínimo da loja", HttpStatus.UNPROCESSABLE_ENTITY),
    ENTREGA_OBRIGATORIA("Escolha a entrega no seu bairro ou a retirada na loja", HttpStatus.UNPROCESSABLE_ENTITY),
    TROCO_MENOR_QUE_TOTAL("O valor para troco é menor que o total do pedido", HttpStatus.UNPROCESSABLE_ENTITY),
    RESGATE_INVALIDO("Quantidade de pontos inválida para resgate", HttpStatus.UNPROCESSABLE_ENTITY),
    INDICACAO_INVALIDA("Este código de indicação não pode ser usado nesta compra", HttpStatus.UNPROCESSABLE_ENTITY),
    CARRINHO_VAZIO("O carrinho não tem itens — não é possível finalizar a compra", HttpStatus.UNPROCESSABLE_ENTITY),
    ESTOQUE_INSUFICIENTE("Quantidade solicitada maior que o estoque disponível desta variante", HttpStatus.UNPROCESSABLE_ENTITY),
    ESTOQUE_MENOR_QUE_RESERVADO("A nova quantidade de estoque é menor que a quantidade já reservada por carrinhos/pedidos em aberto", HttpStatus.UNPROCESSABLE_ENTITY),
    PEDIDO_SITUACAO_INVALIDA("O pedido não está numa situação válida para essa ação", HttpStatus.CONFLICT),
    CUPOM_CODIGO_JA_UTILIZADO("Já existe um cupom com este código nesta loja", HttpStatus.CONFLICT),
    CUPOM_PERCENTUAL_INVALIDO("Cupom percentual não pode passar de 100%", HttpStatus.UNPROCESSABLE_ENTITY),
    CUPOM_INVALIDO("Cupom inválido, vencido, esgotado ou abaixo do valor mínimo do pedido", HttpStatus.UNPROCESSABLE_ENTITY),
    OFERTA_INVALIDA("Oferta inválida", HttpStatus.UNPROCESSABLE_ENTITY),
    FRETE_CEP_INVALIDO("CEP de destino inválido — informe 8 dígitos", HttpStatus.UNPROCESSABLE_ENTITY),
    FRETE_SERVICO_INVALIDO("Serviço de frete inexistente para este carrinho/CEP", HttpStatus.UNPROCESSABLE_ENTITY),
    FRETE_PROVEDOR_INDISPONIVEL("O provedor de frete está indisponível no momento — tente novamente", HttpStatus.BAD_GATEWAY),
    IMAGEM_FORMATO_INVALIDO("Envie uma imagem JPEG, PNG ou WebP", HttpStatus.UNPROCESSABLE_ENTITY),
    IMAGEM_GRANDE("A imagem passa do limite de 5 MB", HttpStatus.UNPROCESSABLE_ENTITY),
    ACESSO_INVALIDO("Link ou sessão inválidos ou expirados. Peça um novo acesso.", HttpStatus.UNPROCESSABLE_ENTITY),
    DEVOLUCAO_NAO_PERMITIDA("Este pedido não pode ser devolvido: fora do prazo, ainda não enviado ou já solicitado", HttpStatus.UNPROCESSABLE_ENTITY),
    DEVOLUCAO_ITEM_INVALIDO("Confira os itens: cada um deve ser do pedido, sem repetir, e até a quantidade comprada", HttpStatus.UNPROCESSABLE_ENTITY),
    DEVOLUCAO_SITUACAO_INVALIDA("A devolução não está numa situação válida para essa ação", HttpStatus.CONFLICT),
    DEVOLUCAO_SEM_JUSTIFICATIVA("Informe a justificativa da recusa", HttpStatus.UNPROCESSABLE_ENTITY),
    DEVOLUCAO_TROCA_INVALIDA("Troca inválida: escolha, para cada item, outra opção ativa do mesmo produto e com o mesmo preço. Para outro produto, peça a devolução", HttpStatus.UNPROCESSABLE_ENTITY),
    DEPOSITO_ERP_INVALIDO("Depósito não encontrado na empresa desta loja", HttpStatus.UNPROCESSABLE_ENTITY),
    PRODUTO_ERP_JA_VINCULADO("Este produto do ERP já está vinculado a outra variante da loja", HttpStatus.CONFLICT),
    LOJA_SEM_MODO_CANAL("A loja não está ligada a um depósito do ERP", HttpStatus.UNPROCESSABLE_ENTITY),
    ERP_INDISPONIVEL("Não foi possível consultar o ERP agora", HttpStatus.SERVICE_UNAVAILABLE),
    CLIENTE_ERP_INVALIDO("Cliente não encontrado no ERP ou loja sem empresa definida", HttpStatus.UNPROCESSABLE_ENTITY),
    AVALIACAO_NAO_PERMITIDA("Só é possível avaliar uma vez um produto de um pedido entregue", HttpStatus.UNPROCESSABLE_ENTITY),
    CONTA_COM_PEDIDO_EM_ANDAMENTO("Há pedido ou devolução em andamento: a conta só pode ser excluída depois de concluídos", HttpStatus.UNPROCESSABLE_ENTITY),
    LOGO_GRANDE("O logo passa do limite de 1 MB", HttpStatus.UNPROCESSABLE_ENTITY),
    MARCA_IMAGEM_GRANDE("A imagem passa do limite de tamanho deste tipo", HttpStatus.UNPROCESSABLE_ENTITY),
    TEMA_FONTE_INVALIDA("Fonte fora da lista permitida", HttpStatus.UNPROCESSABLE_ENTITY),
    TEMA_CSS_INVALIDO("CSS personalizado não permitido", HttpStatus.UNPROCESSABLE_ENTITY),
    TEMA_HOME_INVALIDA("Seções da home inválidas (repetidas)", HttpStatus.UNPROCESSABLE_ENTITY),
    TEMA_LOCALIZACAO_INVALIDA("Moeda ou idioma não suportado", HttpStatus.UNPROCESSABLE_ENTITY),
    MENU_LIMITE("Limite de itens excedido (menu: 12 no cabeçalho, 40 no rodapé; blocos de confiança: 8)", HttpStatus.UNPROCESSABLE_ENTITY),
    PLANO_LIMITE_PRODUTOS("O plano da loja atingiu o limite de produtos; mude de plano para cadastrar mais", HttpStatus.UNPROCESSABLE_ENTITY),
    MENSALIDADE_SITUACAO_INVALIDA("A mensalidade já foi paga ou cancelada", HttpStatus.UNPROCESSABLE_ENTITY),
    MENSALIDADE_COMPETENCIA_INVALIDA("Só é possível gerar a mensalidade do mês atual ou do próximo", HttpStatus.UNPROCESSABLE_ENTITY),
    MENSALIDADE_DATA_PAGAMENTO_INVALIDA("A data do pagamento não pode ser futura", HttpStatus.UNPROCESSABLE_ENTITY),
    IMAGEM_LIMITE("O produto já tem o máximo de 8 imagens", HttpStatus.UNPROCESSABLE_ENTITY),
    IMAGEM_ARMAZENAMENTO("Não foi possível armazenar a imagem", HttpStatus.INTERNAL_SERVER_ERROR),
    PAGAMENTO_REEMBOLSO_EM_CURSO("Há um reembolso em andamento para este pagamento — aguarde e repita a mesma operação", HttpStatus.CONFLICT),
    PAGAMENTO_REEMBOLSO_DESATUALIZADO("O pagamento já teve outro reembolso — atualize a tela e confira o saldo", HttpStatus.CONFLICT),
    PAGAMENTO_REEMBOLSO_FALHOU("O gateway de pagamento não conseguiu processar o reembolso — tente novamente", HttpStatus.BAD_GATEWAY),
    PAGAMENTO_ASSINATURA_INVALIDA("Assinatura do webhook de pagamento inválida", HttpStatus.UNAUTHORIZED),
    BANNER_PERIODO_INVALIDO("O fim do agendamento não pode ser anterior ao início", HttpStatus.UNPROCESSABLE_ENTITY),
    ORDEM_INVALIDA("A lista de ordenação deve conter exatamente os itens existentes, sem repetir", HttpStatus.UNPROCESSABLE_ENTITY),
    LOTE_SEM_ALTERACAO("Informe ao menos uma alteração para aplicar ao lote", HttpStatus.UNPROCESSABLE_ENTITY),
    LOTE_PRODUTO_INVALIDO("Algum produto do lote não existe nesta loja", HttpStatus.UNPROCESSABLE_ENTITY),
    LOTE_AJUSTE_PRECO_INVALIDO("O ajuste de preço deve ficar entre -90% e +500%", HttpStatus.UNPROCESSABLE_ENTITY),
    PAGAMENTO_EVENTO_INVALIDO("Evento de pagamento ilegível ou de tipo não tratado", HttpStatus.BAD_REQUEST),
    PAGAMENTO_CARTAO_INVALIDO("Dados do cartão inválidos", HttpStatus.UNPROCESSABLE_ENTITY),
    PAGAMENTO_CARTAO_TOKEN_INVALIDO("Token do cartão inválido ou expirado — informe o cartão novamente", HttpStatus.UNPROCESSABLE_ENTITY),
    PAGAMENTO_PARCELAS_INVALIDAS("Número de parcelas não permitido para esta compra", HttpStatus.UNPROCESSABLE_ENTITY),
    PAGAMENTO_ESTADO_INVALIDO("O pagamento não está em uma situação que permita esta operação", HttpStatus.CONFLICT),
    PAGAMENTO_VALOR_REEMBOLSO_INVALIDO("Valor de reembolso inválido ou maior que o saldo do pagamento", HttpStatus.UNPROCESSABLE_ENTITY),
    PAGAMENTO_CONFIG_INVALIDA("Configuração de pagamento inválida", HttpStatus.UNPROCESSABLE_ENTITY),
    PAGAMENTO_SIMULACAO_INDISPONIVEL("A confirmação simulada de pagamento está desligada neste ambiente", HttpStatus.NOT_FOUND),
    PAGAMENTO_GATEWAY_INDISPONIVEL("O provedor de pagamento não respondeu — tente novamente em instantes", HttpStatus.BAD_GATEWAY),
    PAGINA_SLUG_JA_UTILIZADO("Já existe uma página com este endereço (slug) nesta loja", HttpStatus.CONFLICT),
    USUARIO_LOJA_EMAIL_JA_UTILIZADO("Este e-mail já é usuário desta loja", HttpStatus.CONFLICT),
    DOMINIO_JA_UTILIZADO("Este domínio já está ligado a outra loja", HttpStatus.CONFLICT),
    FRETE_REGRA_INVALIDA("Regra de frete inválida: o CEP inicial não pode ser maior que o final", HttpStatus.UNPROCESSABLE_ENTITY),
    CONFIGURACAO_LOJA_INVALIDA("Configuração da loja inválida", HttpStatus.UNPROCESSABLE_ENTITY),
    FORMA_PAGAMENTO_DESATIVADA("Esta forma de pagamento está desativada nesta loja", HttpStatus.UNPROCESSABLE_ENTITY),
    ENTREGADOR_INDISPONIVEL("Entregador inativo ou de outra loja", HttpStatus.CONFLICT),
    CODIGO_ENTREGA_INVALIDO("Código de entrega incorreto", HttpStatus.CONFLICT),
    CODIGO_ENTREGA_BLOQUEADO("Código errado muitas vezes: peça para a loja reatribuir o pedido", HttpStatus.CONFLICT),
    PAGAMENTO_NAO_APLICAVEL("Esta operação não se aplica à forma de pagamento do pedido", HttpStatus.UNPROCESSABLE_ENTITY);

    private final String mensagemPadrao;
    private final HttpStatus httpStatusPadrao;

    LojaVirtualErrorCode(String mensagemPadrao, HttpStatus httpStatusPadrao) {
        this.mensagemPadrao = mensagemPadrao;
        this.httpStatusPadrao = httpStatusPadrao;
    }

    @Override
    public String codigo() {
        return "LOJA_" + name();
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
