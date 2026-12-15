-- Senha definida por outra pessoa (criação ou redefinição pelo administrador): o próprio usuário precisa trocá-la.
ALTER TABLE usuario ADD COLUMN senha_provisoria BOOLEAN NOT NULL DEFAULT FALSE COMMENT 'TRUE = trocar a senha no primeiro acesso';
