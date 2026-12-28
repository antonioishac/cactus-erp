-- Disponibilidade do produto por filial (EST-20). Sem linha = disponível.
CREATE TABLE produto_filial_indisponivel (
    empresa_id BIGINT NOT NULL,
    produto_id BIGINT NOT NULL,
    PRIMARY KEY (empresa_id, produto_id),
    KEY ix_produto_filial_indisp_produto (produto_id),
    CONSTRAINT fk_produto_filial_indisp_produto FOREIGN KEY (produto_id) REFERENCES produto (id) ON DELETE CASCADE,
    CONSTRAINT fk_produto_filial_indisp_empresa FOREIGN KEY (empresa_id) REFERENCES empresa (id) ON DELETE CASCADE
) ENGINE=InnoDB;
