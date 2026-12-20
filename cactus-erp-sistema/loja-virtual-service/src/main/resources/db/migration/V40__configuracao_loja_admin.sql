-- Administração da loja: SEO, domínio, retirada, e-mails, páginas institucionais, menus, tabela de frete e usuários.
CREATE TABLE loja_configuracao (
    id                          BIGINT       NOT NULL AUTO_INCREMENT,
    loja_id                     BIGINT       NOT NULL,
    seo_titulo                  VARCHAR(70)  NULL,
    seo_descricao               VARCHAR(160) NULL,
    seo_palavras                VARCHAR(255) NULL,
    indexavel                   BOOLEAN      NOT NULL DEFAULT TRUE COMMENT 'FALSE = noindex (loja em construção)',
    google_analytics_id         VARCHAR(30)  NULL,
    meta_pixel_id               VARCHAR(30)  NULL,
    dominio_proprio             VARCHAR(120) NULL COMMENT 'Domínio próprio apontado para a vitrine (ex.: www.minhaloja.com.br)',
    retirada_ativa              BOOLEAN      NOT NULL DEFAULT TRUE,
    retirada_endereco           VARCHAR(300) NULL,
    retirada_prazo_horas        INT          NOT NULL DEFAULT 24,
    retirada_instrucoes         VARCHAR(300) NULL,
    email_remetente_nome        VARCHAR(80)  NULL,
    email_responder_para        VARCHAR(120) NULL,
    email_copia_lojista         VARCHAR(120) NULL COMMENT 'Recebe aviso de novo pedido',
    email_assinatura            VARCHAR(500) NULL,
    email_aviso_novo_pedido     BOOLEAN      NOT NULL DEFAULT TRUE,
    email_confirmacao_cliente   BOOLEAN      NOT NULL DEFAULT TRUE,
    email_envio_cliente         BOOLEAN      NOT NULL DEFAULT TRUE,
    email_carrinho_abandonado   BOOLEAN      NOT NULL DEFAULT TRUE,
    data_criacao                DATETIME(6)  NOT NULL,
    data_atualizacao            DATETIME(6)  NOT NULL,
    criado_por                  VARCHAR(100) NULL,
    atualizado_por              VARCHAR(100) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_loja_configuracao_loja (loja_id),
    UNIQUE KEY uk_loja_configuracao_dominio (dominio_proprio)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE loja_pagina (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    loja_id           BIGINT       NOT NULL,
    slug              VARCHAR(80)  NOT NULL,
    titulo            VARCHAR(120) NOT NULL,
    conteudo          TEXT         NOT NULL COMMENT 'Texto puro (parágrafos separados por linha em branco); a vitrine nunca interpreta HTML',
    situacao          CHAR(1)      NOT NULL DEFAULT 'A',
    data_criacao      DATETIME(6)  NOT NULL,
    data_atualizacao  DATETIME(6)  NOT NULL,
    criado_por        VARCHAR(100) NULL,
    atualizado_por    VARCHAR(100) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_loja_pagina_slug (loja_id, slug)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE loja_menu_item (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    loja_id           BIGINT       NOT NULL,
    posicao           VARCHAR(10)  NOT NULL COMMENT 'CABECALHO | RODAPE',
    rotulo            VARCHAR(60)  NOT NULL,
    url               VARCHAR(300) NOT NULL COMMENT 'Caminho interno (/pagina/trocas) ou URL absoluta',
    ordem             INT          NOT NULL DEFAULT 0,
    situacao          CHAR(1)      NOT NULL DEFAULT 'A',
    data_criacao      DATETIME(6)  NOT NULL,
    data_atualizacao  DATETIME(6)  NOT NULL,
    criado_por        VARCHAR(100) NULL,
    atualizado_por    VARCHAR(100) NULL,
    PRIMARY KEY (id),
    KEY idx_loja_menu_vitrine (loja_id, situacao, posicao, ordem)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE loja_frete_regra (
    id                BIGINT         NOT NULL AUTO_INCREMENT,
    loja_id           BIGINT         NOT NULL,
    nome              VARCHAR(80)    NOT NULL,
    cep_inicio        CHAR(8)        NOT NULL,
    cep_fim           CHAR(8)        NOT NULL,
    peso_max_kg       DECIMAL(10, 3) NULL COMMENT 'NULL = sem limite de peso',
    valor_base        DECIMAL(18, 2) NOT NULL DEFAULT 0,
    valor_por_kg      DECIMAL(18, 2) NOT NULL DEFAULT 0,
    prazo_dias        INT            NOT NULL DEFAULT 5,
    gratis_acima      DECIMAL(18, 2) NULL COMMENT 'NULL = nunca grátis; vale só para esta regra',
    situacao          CHAR(1)        NOT NULL DEFAULT 'A',
    data_criacao      DATETIME(6)    NOT NULL,
    data_atualizacao  DATETIME(6)    NOT NULL,
    criado_por        VARCHAR(100)   NULL,
    atualizado_por    VARCHAR(100)   NULL,
    PRIMARY KEY (id),
    KEY idx_loja_frete_regra (loja_id, situacao, cep_inicio, cep_fim)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE loja_usuario (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    loja_id           BIGINT       NOT NULL,
    nome              VARCHAR(120) NOT NULL,
    email             VARCHAR(120) NOT NULL,
    papel             VARCHAR(20)  NOT NULL COMMENT 'ADMINISTRADOR | GERENTE | PEDIDOS | CATALOGO | MARKETING',
    situacao          CHAR(1)      NOT NULL DEFAULT 'A',
    data_criacao      DATETIME(6)  NOT NULL,
    data_atualizacao  DATETIME(6)  NOT NULL,
    criado_por        VARCHAR(100) NULL,
    atualizado_por    VARCHAR(100) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_loja_usuario_email (loja_id, email)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_carrinho_abandonado_loja ON carrinho (loja_id, situacao, data_atualizacao);
CREATE INDEX idx_cliente_loja_busca ON cliente_loja (loja_id, nome);

ALTER TABLE loja_config_pagamento
    ADD COLUMN pix_ativo    BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN cartao_ativo BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN boleto_ativo BOOLEAN NOT NULL DEFAULT TRUE;
