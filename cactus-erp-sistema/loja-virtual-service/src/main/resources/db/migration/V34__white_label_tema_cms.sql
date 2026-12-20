-- White label: tema visual, imagens de marca, moeda/idioma e blocos de confiança.
-- SEO, domínio próprio, páginas institucionais e menus vivem em loja_configuracao / loja_pagina / loja_menu_item (V40).
CREATE TABLE loja_tema (
    id                    BIGINT        NOT NULL AUTO_INCREMENT,
    loja_id               BIGINT        NOT NULL,
    cor_fundo             CHAR(7)       NULL,
    cor_texto             CHAR(7)       NULL,
    cor_fundo_escuro      CHAR(7)       NULL,
    cor_texto_escuro      CHAR(7)       NULL,
    fonte                 VARCHAR(40)   NOT NULL DEFAULT 'Inter',
    raio_borda            INT           NOT NULL DEFAULT 8,
    estilo_botao          VARCHAR(12)   NOT NULL DEFAULT 'ARREDONDADO',
    estilo_card           VARCHAR(10)   NOT NULL DEFAULT 'SOMBRA',
    densidade             VARCHAR(12)   NOT NULL DEFAULT 'CONFORTAVEL',
    modo_tema             VARCHAR(10)   NOT NULL DEFAULT 'CLARO',
    colunas_grade         INT           NOT NULL DEFAULT 4,
    home_secoes           VARCHAR(200)  NULL COMMENT 'SECAO:1|0 separados por vírgula, na ordem de exibição',
    css_customizado       TEXT          NULL COMMENT 'Já validado na gravação',
    logo_escuro_chave     VARCHAR(100)  NULL,
    favicon_chave         VARCHAR(100)  NULL,
    imagem_social_chave   VARCHAR(100)  NULL,
    moeda                 CHAR(3)       NOT NULL DEFAULT 'BRL',
    idioma                VARCHAR(5)    NOT NULL DEFAULT 'pt-BR',
    texto_parcelamento    VARCHAR(160)  NULL,
    aviso_link            VARCHAR(300)  NULL,
    data_criacao          DATETIME(6)   NOT NULL,
    data_atualizacao      DATETIME(6)   NOT NULL,
    criado_por            VARCHAR(100)  NULL,
    atualizado_por        VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_loja_tema_loja (loja_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE loja_bloco_confianca (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    loja_id           BIGINT       NOT NULL,
    icone             VARCHAR(30)  NOT NULL DEFAULT 'check',
    titulo            VARCHAR(60)  NOT NULL,
    descricao         VARCHAR(160) NULL,
    ordem             INT          NOT NULL DEFAULT 0,
    data_criacao      DATETIME(6)  NOT NULL,
    data_atualizacao  DATETIME(6)  NOT NULL,
    criado_por        VARCHAR(100) NULL,
    atualizado_por    VARCHAR(100) NULL,
    PRIMARY KEY (id),
    KEY idx_loja_bloco_confianca (loja_id, ordem)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
