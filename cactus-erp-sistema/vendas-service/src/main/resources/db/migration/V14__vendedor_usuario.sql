-- Vínculo vendedor <-> usuário logado, base da alçada de desconto.
ALTER TABLE vendedor
    ADD COLUMN usuario_id BIGINT NULL,
    ADD CONSTRAINT uk_vendedor_usuario UNIQUE (usuario_id);
