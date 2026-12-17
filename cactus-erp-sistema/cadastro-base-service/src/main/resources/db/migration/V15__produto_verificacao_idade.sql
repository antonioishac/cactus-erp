-- Produto restrito por idade (bebida alcoólica, tabaco): o PDV/quiosque chama o atendente para conferir.
ALTER TABLE `produto`
    ADD COLUMN `exige_verificacao_idade` TINYINT(1) NOT NULL DEFAULT 0 AFTER `ippt`;
