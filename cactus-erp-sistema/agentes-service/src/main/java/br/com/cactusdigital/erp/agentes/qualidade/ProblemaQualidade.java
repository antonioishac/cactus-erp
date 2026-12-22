package br.com.cactusdigital.erp.agentes.qualidade;

/** Tipos de problema que o agente de qualidade de cadastro detecta em produto. */
public enum ProblemaQualidade {
    NCM_INVALIDO,
    GTIN_INVALIDO,
    DESCRICAO_FORA_PADRAO,
    UNIDADE_INCOERENTE,
    DUPLICADO_PROVAVEL,
    SEM_CATEGORIA,
    SEM_MARCA;

    /** Campo do produto que a correção altera (nulo quando não há correção automática, como nos duplicados). */
    public enum Campo { NCM, GTIN, NOME, UNIDADE, MARCA, SUBGRUPO }

    /** De onde veio o valor sugerido: regra determinística ou o modelo (só categoria, marca e descrição). */
    public enum Origem { REGRA, MODELO }
}
