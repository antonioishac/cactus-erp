package br.com.cactusdigital.erp.fiscal.exception;

import br.com.cactusdigital.erp.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * Catálogo de códigos de erro de negócio do {@code fiscal-service}. Toda
 * {@link br.com.cactusdigital.erp.common.exception.BusinessException}/
 * {@link br.com.cactusdigital.erp.common.exception.ConflictException} lançada neste
 * módulo usa um código daqui — nunca uma string solta.
 */
public enum FiscalErrorCode implements ErrorCode {

    VENDA_JA_TEM_NOTA_FISCAL("Esta venda já tem uma nota fiscal eletrônica gerada", HttpStatus.CONFLICT),
    VENDA_SITUACAO_INVALIDA_PARA_NOTA_FISCAL("A venda precisa estar CONFIRMADA para gerar nota fiscal", HttpStatus.UNPROCESSABLE_ENTITY),
    DOCUMENTO_EM_TRANSMISSAO("Documento em transmissão: aguarde o retorno e atualize a tela (sem resposta, tente de novo em 5 minutos)", HttpStatus.CONFLICT),
    NOTA_FISCAL_SITUACAO_INVALIDA("A nota fiscal não está numa situação válida para essa ação", HttpStatus.CONFLICT),
    EMPRESA_SEM_CONFIGURACAO_FISCAL("A empresa não tem configuração fiscal cadastrada (certificado/série/ambiente)", HttpStatus.UNPROCESSABLE_ENTITY),
    FALHA_INTEGRACAO_VENDAS("Falha ao consultar a venda no vendas-service", HttpStatus.BAD_GATEWAY),
    PRODUTO_SEM_CLASSIFICACAO_IBS_CBS("Produto sem classificação de IBS/CBS — obrigatória em NF-e de emitente do Regime Normal desde 03/08/2026", HttpStatus.UNPROCESSABLE_ENTITY),
    SIMPLES_NACIONAL_IBS_CBS_SEM_CONFIGURACAO("IBS/CBS do Simples Nacional sem configuração", HttpStatus.UNPROCESSABLE_ENTITY),
    CLASSIFICACAO_IBS_CBS_NAO_SUPORTADA("Classificação de IBS/CBS do produto ainda não é emitida pelo ERP", HttpStatus.UNPROCESSABLE_ENTITY),
    FALHA_INTEGRACAO_CADASTRO("Falha ao consultar cadastro base (cliente/produto/empresa/transportadora)", HttpStatus.BAD_GATEWAY),
    FALHA_INTEGRACAO_OS("Falha ao consultar a OS no os-service", HttpStatus.BAD_GATEWAY),
    FALHA_COMUNICACAO_ACBR("Falha ao comunicar com o ACBr Monitor", HttpStatus.BAD_GATEWAY),
    EMITENTE_SEM_UF("A empresa emitente não tem UF cadastrada — complete o endereço da empresa antes de emitir", HttpStatus.UNPROCESSABLE_ENTITY),
    CERTIFICADO_NAO_CONFIGURADO("A empresa não tem certificado digital A1 configurado para emissão", HttpStatus.UNPROCESSABLE_ENTITY),
    PACOTE_CONTADOR_INVALIDO("Não foi possível montar o pacote do contador", HttpStatus.UNPROCESSABLE_ENTITY),
    CERTIFICADO_INVALIDO("O certificado digital da empresa não pôde ser usado (arquivo, senha ou validade)", HttpStatus.UNPROCESSABLE_ENTITY),
    CERTIFICADO_A3_NAO_SUPORTADO("Certificado A3 (token/cartão) indisponível neste servidor: use um certificado A1 ou um alias A3 (WINDOWS_MY/PKCS11) configurado em cactus.fiscal.certificados", HttpStatus.UNPROCESSABLE_ENTITY),
    CERTIFICADO_SOMENTE_HOMOLOGACAO("Este certificado só pode ser usado em homologação (tpAmb=2): operação em produção recusada", HttpStatus.UNPROCESSABLE_ENTITY),
    CERTIFICADO_PIN_INVALIDO("PIN do token recusado: nenhuma nova tentativa será feita para não bloquear o token — confira o PIN no utilitário do fabricante e reinicie o serviço", HttpStatus.UNPROCESSABLE_ENTITY),
    CERTIFICADO_PIN_INDISPONIVEL("O PIN do token só pode ser digitado interativamente no processo local (console); este processo não tem entrada interativa e o PIN nunca vem de configuração", HttpStatus.UNPROCESSABLE_ENTITY),
    CERTIFICADO_TOKEN_INDISPONIVEL("Token/cartão do certificado A3 ausente ou driver indisponível — conecte o token e tente novamente (sem retentativa automática)", HttpStatus.UNPROCESSABLE_ENTITY),
    CADEIA_CERTIFICADOS_NAO_CONFIGURADA("A cadeia de certificados TLS da SEFAZ não está configurada para este ambiente (cactus.fiscal.cadeia-certificados)", HttpStatus.UNPROCESSABLE_ENTITY),
    EMISSAO_PRODUCAO_DESABILITADA("Emissão em produção desabilitada neste servidor (cactus.fiscal.permitir-producao=false)", HttpStatus.UNPROCESSABLE_ENTITY),
    DOCUMENTO_FISCAL_INVALIDO("O documento fiscal montado não passou na validação de leiaute (nada foi enviado à SEFAZ)", HttpStatus.UNPROCESSABLE_ENTITY),
    TRIBUTACAO_ITEM_NAO_SUPORTADA("A tributação de um item ainda não é emitida pelo ERP", HttpStatus.UNPROCESSABLE_ENTITY),
    OPERACAO_INTERESTADUAL_NAO_SUPORTADA("Os itens desta NF-e não correspondem à UF/situação atual do destinatário: gere a NF-e novamente", HttpStatus.UNPROCESSABLE_ENTITY),
    DANFCE_NAO_CONFIGURADO("O DANFCE precisa do CSC da empresa e das URLs de QR Code da UF", HttpStatus.UNPROCESSABLE_ENTITY),
    DATA_SAIDA_ANTERIOR_A_EMISSAO("A data de saída é anterior à emissão: informe-a novamente", HttpStatus.UNPROCESSABLE_ENTITY),
    NFE_PEDIDO_NAO_SUPORTADA("A NF-e deste pedido da loja não pode ser emitida", HttpStatus.UNPROCESSABLE_ENTITY),
    DEVOLUCAO_NAO_SUPORTADA("Esta devolução não pode ser emitida", HttpStatus.UNPROCESSABLE_ENTITY),
    TRIBUTACAO_NAO_CONFIGURADA("Falta dado no cadastro tributário para emitir este documento", HttpStatus.UNPROCESSABLE_ENTITY),
    DESTINATARIO_SEM_ENDERECO("O destinatário da NF-e precisa ter endereço com código IBGE do município", HttpStatus.UNPROCESSABLE_ENTITY),
    FALHA_COMUNICACAO_SEFAZ("Falha de comunicação com a SEFAZ — nada foi alterado, tente novamente", HttpStatus.BAD_GATEWAY),
    NFCE_REGIME_NAO_SUPORTADO("NFC-e de empresa do Regime Normal (CRT 3) exige a tributação de ICMS/PIS/COFINS em cada item — itens sem esses dados não são emitidos", HttpStatus.UNPROCESSABLE_ENTITY),
    NFCE_ITEM_TRIBUTACAO_NAO_SUPORTADA("Tributação do item ainda não é emitida na NFC-e do Regime Normal (CST de ICMS/PIS/COFINS fora do conjunto suportado)", HttpStatus.UNPROCESSABLE_ENTITY),
    CARTA_CORRECAO_LIMITE("Limite de 20 cartas de correção por NF-e atingido", HttpStatus.UNPROCESSABLE_ENTITY),
    INUTILIZACAO_FAIXA_INVALIDA("Faixa de inutilização inválida", HttpStatus.UNPROCESSABLE_ENTITY),
    INUTILIZACAO_FAIXA_COM_NOTA("Um ou mais números da faixa já pertencem a uma NF-e do ERP — só número que nunca virou documento pode ser inutilizado", HttpStatus.CONFLICT),
    INUTILIZACAO_FAIXA_JA_INUTILIZADA("Um ou mais números da faixa já foram inutilizados", HttpStatus.CONFLICT),
    XML_NAO_DISPONIVEL("Esta nota fiscal não tem XML processado (só notas AUTORIZADA/DENEGADA têm)", HttpStatus.NOT_FOUND),
    SEFAZ_REJEITOU_DOCUMENTO("A SEFAZ rejeitou o documento fiscal", HttpStatus.UNPROCESSABLE_ENTITY),
    RPS_JA_USADO("Já existe uma NFS-e com este número e série de RPS", HttpStatus.CONFLICT),
    RPS_NUMERACAO_NAO_CONFIGURADA("Informe o número do RPS ou configure a série e o próximo número de NFS-e na empresa",
            HttpStatus.UNPROCESSABLE_ENTITY),
    OS_JA_TEM_NOTA_SERVICO("Esta OS já tem uma nota de serviço gerada", HttpStatus.CONFLICT),
    OS_ORCAMENTO_NAO_APROVADO("A OS precisa ter o orçamento aprovado para gerar nota de serviço", HttpStatus.UNPROCESSABLE_ENTITY),
    OS_SEM_ITEM_SERVICO("A OS não tem nenhum item do tipo SERVICO para faturar", HttpStatus.UNPROCESSABLE_ENTITY),
    VENDA_JA_TEM_CTE("Esta venda já tem um CT-e gerado", HttpStatus.CONFLICT),
    VENDA_SITUACAO_INVALIDA_PARA_CTE("A venda precisa estar CONFIRMADA para gerar CT-e", HttpStatus.UNPROCESSABLE_ENTITY),
    VENDA_SEM_FRETE("A venda não tem frete definido (POST /vendas/{id}/frete) — necessário para gerar CT-e", HttpStatus.UNPROCESSABLE_ENTITY),
    FRETE_SEM_TRANSPORTADORA("O frete da venda não tem transportadora definida", HttpStatus.UNPROCESSABLE_ENTITY),
    FALHA_INTEGRACAO_LOJA_VIRTUAL("Falha ao consultar o loja-virtual-service", HttpStatus.BAD_GATEWAY),
    PEDIDO_JA_TEM_NOTA_CONSUMIDOR("Este pedido já tem uma NFC-e gerada", HttpStatus.CONFLICT),
    PEDIDO_SITUACAO_INVALIDA_PARA_NOTA_CONSUMIDOR("O pedido precisa estar PAGO para gerar NFC-e", HttpStatus.UNPROCESSABLE_ENTITY),
    LOJA_SEM_EMPRESA_VINCULADA("Esta loja não tem empresaId vinculado — configure antes de emitir NFC-e", HttpStatus.UNPROCESSABLE_ENTITY),
    ITEM_SEM_TRIBUTACAO_CONFIGURADA("Um ou mais itens do pedido não têm NCM/CSOSN configurado na variante — não é possível gerar NFC-e", HttpStatus.UNPROCESSABLE_ENTITY),
    MDFE_CTE_NAO_AUTORIZADO("Todo CT-e vinculado ao MDF-e precisa estar AUTORIZADA", HttpStatus.UNPROCESSABLE_ENTITY),
    MDFE_CTE_DE_OUTRA_EMPRESA("Todo CT-e vinculado ao MDF-e precisa ser da mesma empresa emitente do manifesto", HttpStatus.UNPROCESSABLE_ENTITY),
    MDFE_CTE_JA_VINCULADO("Um ou mais CT-e já estão vinculados a outro MDF-e", HttpStatus.CONFLICT),
    MDFE_CTE_DUPLICADO_NA_REQUISICAO("O mesmo CT-e foi informado mais de uma vez", HttpStatus.UNPROCESSABLE_ENTITY),
    MDFE_VIAGEM_INTERESTADUAL_NAO_SUPORTADA("Só viagem intra-UF é suportada nesta fase — o destinatário de todo CT-e precisa estar na mesma UF do emitente", HttpStatus.UNPROCESSABLE_ENTITY),
    MDFE_NFE_NAO_AUTORIZADA("Toda NF-e do MDF-e precisa estar AUTORIZADA e não ser de devolução", HttpStatus.UNPROCESSABLE_ENTITY),
    MDFE_NFE_DE_OUTRA_EMPRESA("Toda NF-e do MDF-e precisa ser da empresa emitente", HttpStatus.UNPROCESSABLE_ENTITY),
    MDFE_NFE_JA_VINCULADA("Uma ou mais NF-e já estão em outro MDF-e", HttpStatus.CONFLICT),
    MDFE_NFE_DUPLICADA_NA_REQUISICAO("A mesma NF-e foi informada mais de uma vez", HttpStatus.UNPROCESSABLE_ENTITY),
    MDFE_NFE_AMBIENTE_DIFERENTE("A NF-e é de ambiente diferente do configurado na empresa", HttpStatus.UNPROCESSABLE_ENTITY),
    NFE_VINCULADA_A_MDFE("A NF-e está em um MDF-e ativo — cancele ou exclua o MDF-e antes", HttpStatus.CONFLICT),
    MDFE_EVENTO_SITUACAO_INVALIDA("Encerramento e cancelamento só são possíveis num MDF-e AUTORIZADA", HttpStatus.CONFLICT),
    MDFE_PRAZO_CANCELAMENTO_EXPIRADO("O MDF-e só pode ser cancelado em até 24 horas após a autorização — passado isso, encerre-o", HttpStatus.UNPROCESSABLE_ENTITY),
    MDFE_DADOS_OBRIGATORIOS("Faltam dados obrigatórios do MDF-e", HttpStatus.UNPROCESSABLE_ENTITY),
    MDFE_MUNICIPIO_ENCERRAMENTO_INVALIDO("O município de encerramento precisa pertencer à UF do manifesto", HttpStatus.UNPROCESSABLE_ENTITY),
    MDFE_DATA_ENCERRAMENTO_INVALIDA("A data de encerramento não pode ser anterior ao início da viagem nem futura", HttpStatus.UNPROCESSABLE_ENTITY),
    MDFE_EMITENTE_SEM_ENDERECO("A empresa emitente não tem UF e código IBGE de município cadastrados — necessários para UF da viagem e município de carregamento", HttpStatus.UNPROCESSABLE_ENTITY),
    MDFE_DESTINATARIO_SEM_ENDERECO("O destinatário de um CT-e vinculado não tem endereço com código IBGE de município — necessário para o município de descarga", HttpStatus.UNPROCESSABLE_ENTITY),
    CTE_PARTICIPANTE_INVALIDO("Participante do CT-e faltando ou incoerente com o tomador", HttpStatus.UNPROCESSABLE_ENTITY),
    CTE_COBRANCA_INVALIDA("Cobrança do CT-e incoerente", HttpStatus.UNPROCESSABLE_ENTITY),
    CTE_SEM_DOCUMENTOS("O CT-e precisa de ao menos um documento transportado (NF-e por chave ou outro documento)", HttpStatus.UNPROCESSABLE_ENTITY),
    CTE_DOCUMENTO_INVALIDO("Documento transportado do CT-e incompleto ou incoerente com o tipo informado", HttpStatus.UNPROCESSABLE_ENTITY),
    CTE_EVENTO_SITUACAO_INVALIDA("O cancelamento só é possível num CT-e AUTORIZADA", HttpStatus.CONFLICT),
    CTE_PRAZO_CANCELAMENTO_EXPIRADO("O CT-e só pode ser cancelado em até 7 dias após a autorização", HttpStatus.UNPROCESSABLE_ENTITY),
    CTE_VINCULADO_A_MDFE("O CT-e está vinculado a um MDF-e ativo — cancele o MDF-e antes", HttpStatus.CONFLICT),
    CANCELAMENTO_CTE_INDISPONIVEL_NO_PROVEDOR("O cancelamento de CT-e só está disponível com cactus.fiscal.cte.provedor=sefaz", HttpStatus.UNPROCESSABLE_ENTITY),
    DFE_CONSULTA_AGUARDAR("A SEFAZ só aceita nova consulta de distribuição DF-e depois do intervalo mínimo (1 hora após 137/656)", HttpStatus.TOO_MANY_REQUESTS),
    DFE_DOCUMENTO_INVALIDO("Documento da distribuição DF-e inválido ou ilegível", HttpStatus.BAD_GATEWAY),
    DFE_MANIFESTACAO_JUSTIFICATIVA("A operação não realizada (210240) exige justificativa de 15 a 255 caracteres", HttpStatus.UNPROCESSABLE_ENTITY),
    DFE_MANIFESTACAO_CONFLITO("Esta NF-e já tem uma manifestação conclusiva diferente da pedida", HttpStatus.CONFLICT);

    private final String mensagemPadrao;
    private final HttpStatus httpStatusPadrao;

    FiscalErrorCode(String mensagemPadrao, HttpStatus httpStatusPadrao) {
        this.mensagemPadrao = mensagemPadrao;
        this.httpStatusPadrao = httpStatusPadrao;
    }

    @Override
    public String codigo() {
        return "FISCAL_" + name();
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
