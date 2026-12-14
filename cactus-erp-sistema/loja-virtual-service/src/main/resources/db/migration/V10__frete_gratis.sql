-- Regra própria de frete: subtotal a partir do qual os serviços pagos do provedor saem por R$ 0,00 (NULL = sem regra).
ALTER TABLE loja
    ADD COLUMN frete_gratis_acima DECIMAL(18,2) NULL COMMENT 'Subtotal mínimo para frete grátis nos serviços do provedor';
