-- Campos aditivos do TEF por pagamento do PDV (autorizacao, bandeira, parcelas, tefTransacaoId).
-- Todos NULL: pagamentos antigos e envios de PDV sem TEF continuam validos. Base dos recebiveis de cartao/PIX
-- gerados no financeiro-service (idempotencia por dispositivo + tefTransacaoId + parcela).
ALTER TABLE venda_pdv_pagamento
    ADD COLUMN autorizacao       VARCHAR(20) NULL AFTER cartao_debito_credito,
    ADD COLUMN bandeira          VARCHAR(30) NULL AFTER autorizacao,
    ADD COLUMN parcelas          INT         NULL AFTER bandeira,
    ADD COLUMN tef_transacao_id  VARCHAR(30) NULL AFTER parcelas;
