package br.com.cactusdigital.erp.agentes.entity;

/** Provedor de IA em nuvem aceito na chave própria (BYOK). */
public enum ProvedorIa {
    /** API da Anthropic (host fixo; o cliente só informa chave e modelo). */
    ANTHROPIC,
    /** Qualquer API compatível com {@code /chat/completions} da OpenAI (exige URL base HTTPS pública). */
    OPENAI_COMPATIVEL
}
