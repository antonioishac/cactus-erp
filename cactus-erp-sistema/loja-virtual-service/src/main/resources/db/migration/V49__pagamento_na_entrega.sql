-- APP-08: pagamento na entrega, desligado por padrão.
ALTER TABLE loja_config_pagamento ADD COLUMN na_entrega_ativo BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE pedido ADD COLUMN troco_para DECIMAL(18,6) NULL;
