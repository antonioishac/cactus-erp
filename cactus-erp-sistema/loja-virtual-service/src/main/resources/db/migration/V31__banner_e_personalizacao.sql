-- Banners/destaques da home da vitrine e personalização de marca (textos, redes, cores extras).
CREATE TABLE banner_loja (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    loja_id           BIGINT       NOT NULL,
    titulo            VARCHAR(120) NOT NULL,
    subtitulo         VARCHAR(200) NULL,
    texto_botao       VARCHAR(40)  NULL,
    link              VARCHAR(300) NULL COMMENT 'Caminho interno (/categoria/x) ou URL absoluta',
    posicao           VARCHAR(10)  NOT NULL DEFAULT 'HERO' COMMENT 'HERO (carrossel principal) | FAIXA (faixa promocional)',
    imagem_chave      VARCHAR(100) NULL COMMENT 'Arquivo da imagem; a extensão define o tipo',
    ordem             INT          NOT NULL DEFAULT 0,
    inicio_em         DATE         NULL COMMENT 'NULL = já vale',
    fim_em            DATE         NULL COMMENT 'NULL = sem prazo',
    situacao          CHAR(1)      NOT NULL DEFAULT 'A',
    data_criacao      DATETIME(6)  NOT NULL,
    data_atualizacao  DATETIME(6)  NOT NULL,
    criado_por        VARCHAR(100) NULL,
    atualizado_por    VARCHAR(100) NULL,
    PRIMARY KEY (id),
    KEY idx_banner_loja_vitrine (loja_id, situacao, posicao, ordem)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE loja_personalizacao (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    loja_id           BIGINT        NOT NULL,
    cor_secundaria    CHAR(7)       NULL,
    cor_destaque      CHAR(7)       NULL,
    slogan            VARCHAR(120)  NULL,
    texto_anuncio     VARCHAR(160)  NULL COMMENT 'Barra de aviso no topo (ex.: Frete grátis acima de R$ 199)',
    sobre             VARCHAR(1000) NULL,
    whatsapp          VARCHAR(20)   NULL,
    instagram         VARCHAR(100)  NULL,
    facebook          VARCHAR(100)  NULL,
    texto_rodape      VARCHAR(300)  NULL,
    data_criacao      DATETIME(6)   NOT NULL,
    data_atualizacao  DATETIME(6)   NOT NULL,
    criado_por        VARCHAR(100)  NULL,
    atualizado_por    VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_loja_personalizacao_loja (loja_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
