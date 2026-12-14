-- Promoção automática: cupom aplicado no checkout sem o comprador digitar o código.
ALTER TABLE cupom_loja
    ADD COLUMN automatico BOOLEAN NOT NULL DEFAULT FALSE;
