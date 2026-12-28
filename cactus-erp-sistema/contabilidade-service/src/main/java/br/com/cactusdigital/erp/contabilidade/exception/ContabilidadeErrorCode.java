package br.com.cactusdigital.erp.contabilidade.exception;

import br.com.cactusdigital.erp.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * Catálogo de códigos de erro de negócio do {@code contabilidade-service}. Toda
 * {@link br.com.cactusdigital.erp.common.exception.BusinessException}/
 * {@link br.com.cactusdigital.erp.common.exception.ConflictException} lançada neste
 * módulo usa um código daqui — nunca uma string solta.
 */
public enum ContabilidadeErrorCode implements ErrorCode {

    PLANO_CONTA_CODIGO_DUPLICADO("Já existe uma conta com este código nesta empresa", HttpStatus.CONFLICT),
    PLANO_CONTA_PAI_DE_OUTRA_EMPRESA("A conta pai selecionada pertence a outra empresa", HttpStatus.UNPROCESSABLE_ENTITY),
    PLANO_CONTA_PAI_DEVE_SER_SINTETICA("Só uma conta sintética (contaAnalitica=false) pode ser conta pai de outra conta", HttpStatus.UNPROCESSABLE_ENTITY),
    PLANO_CONTA_CICLO_HIERARQUIA("Esta alteração criaria um ciclo na hierarquia do plano de contas", HttpStatus.UNPROCESSABLE_ENTITY),
    PLANO_CONTA_COM_MOVIMENTO_OU_SUBCONTAS("Esta conta tem lançamentos ou subcontas vinculadas e não pode ser excluída", HttpStatus.CONFLICT),
    PLANO_CONTA_NAO_ANALITICA_PARA_LANCAMENTO("Só uma conta analítica pode receber lançamento — esta conta é sintética/agrupadora", HttpStatus.UNPROCESSABLE_ENTITY),
    PLANO_CONTA_DE_OUTRA_EMPRESA("Esta conta pertence a outra empresa, diferente da empresa do lançamento", HttpStatus.UNPROCESSABLE_ENTITY),
    CENTRO_CUSTO_CODIGO_DUPLICADO("Já existe um centro de custo com este código nesta empresa", HttpStatus.CONFLICT),
    CENTRO_CUSTO_DE_OUTRA_EMPRESA("Este centro de custo pertence a outra empresa, diferente da empresa do lançamento", HttpStatus.UNPROCESSABLE_ENTITY),
    LANCAMENTO_PARTIDAS_INSUFICIENTES("Um lançamento contábil precisa de pelo menos 2 partidas (débito e crédito)", HttpStatus.UNPROCESSABLE_ENTITY),
    LANCAMENTO_PARTIDA_DOBRADA_DIVERGENTE("A soma dos débitos precisa ser exatamente igual à soma dos créditos", HttpStatus.UNPROCESSABLE_ENTITY),
    LANCAMENTO_JA_ESTORNADO("Este lançamento já foi estornado anteriormente", HttpStatus.CONFLICT),
    LANCAMENTO_E_UM_ESTORNO("Este lançamento já é o estorno de outro — não é possível estornar um estorno", HttpStatus.UNPROCESSABLE_ENTITY),
    REGRA_CONTABILIZACAO_DUPLICADA("Já existe uma regra de contabilização para este evento nesta empresa", HttpStatus.CONFLICT),
    REGRA_CONTABILIZACAO_CONTAS_IGUAIS("A conta de débito e a de crédito da regra precisam ser diferentes", HttpStatus.UNPROCESSABLE_ENTITY),
    LANCAMENTO_ORIGEM_NAO_CONTABILIZADA("Não há lançamento contábil gerado por este evento/origem — nada a estornar", HttpStatus.UNPROCESSABLE_ENTITY),
    LANCAMENTO_ORIGEM_JA_ESTORNADA("Esta origem já foi contabilizada e estornada; não pode ser contabilizada de novo", HttpStatus.CONFLICT),
    REGRA_CONTABILIZACAO_NAO_ENCONTRADA("Não há regra de contabilização ativa para este evento nesta empresa", HttpStatus.UNPROCESSABLE_ENTITY),
    REGRA_CONTABILIZACAO_SEM_CONTAS("Informe o par conta de débito/crédito ou a lista de partidas da regra", HttpStatus.UNPROCESSABLE_ENTITY),
    REGRA_CONTABILIZACAO_MODO_AMBIGUO("Use o par conta de débito/crédito OU a lista de partidas, não os dois ao mesmo tempo", HttpStatus.UNPROCESSABLE_ENTITY),
    REGRA_PARTIDAS_SEM_DEBITO_OU_CREDITO("A regra precisa de pelo menos uma partida de débito e uma de crédito", HttpStatus.UNPROCESSABLE_ENTITY),
    REGRA_RATEIO_PERCENTUAL_INVALIDO("Em cada grupo (tipo + base de valor) os percentuais de rateio precisam somar exatamente 100", HttpStatus.UNPROCESSABLE_ENTITY),
    REGRA_PARTIDA_DOBRADA_DIVERGENTE("As partidas da regra não fecham: débitos e créditos precisam cobrir os mesmos componentes do valor", HttpStatus.UNPROCESSABLE_ENTITY),
    ORCAMENTO_CONTA_SEM_RESULTADO("Só contas de receita ou despesa recebem orçamento", HttpStatus.UNPROCESSABLE_ENTITY),
    EVENTO_COMPONENTES_INCONSISTENTES("Principal + juros + multa - desconto precisa ser igual ao valor do evento", HttpStatus.UNPROCESSABLE_ENTITY);

    private final String mensagemPadrao;
    private final HttpStatus httpStatusPadrao;

    ContabilidadeErrorCode(String mensagemPadrao, HttpStatus httpStatusPadrao) {
        this.mensagemPadrao = mensagemPadrao;
        this.httpStatusPadrao = httpStatusPadrao;
    }

    @Override
    public String codigo() {
        return "CONTABIL_" + name();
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
