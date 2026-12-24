-- pRedAliq do cClassTrib no "resolvido padrão" do produto, para a NFC-e do PDV emitir CST 200 com gRed.
ALTER TABLE produto
    ADD COLUMN percentual_reducao_ibs_padrao DECIMAL(7,4) NULL,
    ADD COLUMN percentual_reducao_cbs_padrao DECIMAL(7,4) NULL;

-- Produtos já classificados: preenche e carimba para o PDV recebê-los pelo cursor de sincronização.
UPDATE produto p
    JOIN classificacao_tributaria_ibs_cbs c ON c.codigo = p.classificacao_ibs_cbs_padrao
SET p.percentual_reducao_ibs_padrao = c.percentual_reducao_ibs,
    p.percentual_reducao_cbs_padrao = c.percentual_reducao_cbs,
    p.data_atualizacao = UTC_TIMESTAMP(6)
WHERE p.cst_ibs_cbs_padrao = '200';
