package br.com.cactusdigital.erp.common.report;

import java.util.Collection;
import java.util.Map;

/**
 * Resolve, em LOTE, os nomes de uma coleção de ids que pertencem a outro serviço (dono do dado) —
 * usado só pra exportação de relatório (PDF/Excel), onde "#id" não serve pra quem lê o arquivo.
 * Use via {@link NomeResolver}, que garante a degradação pra "#id" se a resolução falhar.
 */
@FunctionalInterface
public interface NomeLookup {

    /** Mapa id -> nome. Ids desconhecidos simplesmente não aparecem no mapa. */
    Map<Long, String> resolver(Collection<Long> ids);
}
