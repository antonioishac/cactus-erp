-- Marca quais status encerram a OS; o encerramento move a OS para o primeiro deles e a reabertura volta ao anterior.
ALTER TABLE os_status ADD COLUMN finaliza TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'Status final da OS';
ALTER TABLE os_abertura ADD COLUMN status_anterior_id BIGINT NULL COMMENT 'Status antes do encerramento';

UPDATE os_status SET finaliza = 1 WHERE codigo IN ('FN', 'EN', 'CA');

-- OS já encerradas que continuavam com status em aberto
UPDATE os_abertura a
    JOIN os_status atual ON atual.id = a.os_status_id AND atual.finaliza = 0
    JOIN (SELECT MIN(id) AS id FROM os_status WHERE finaliza = 1 AND situacao = 'A') destino ON destino.id IS NOT NULL
SET a.status_anterior_id = a.os_status_id, a.os_status_id = destino.id
WHERE a.data_fim IS NOT NULL;
