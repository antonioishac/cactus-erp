package br.com.cactusdigital.erp.common.report;

import java.util.List;
import java.util.Map;

/** Linhas já na ordem de exibição: cabeçalhos de grupo, detalhes, subtotais e total geral. */
public record ResultadoRelatorio(List<ColunaRelatorio> colunas, List<Linha> linhas, int totalRegistros,
        String filtrosAplicados) {

    public enum TipoLinha { GRUPO, DETALHE, SUBTOTAL, TOTAL }

    /** {@code rotulo} vem vazio no detalhe; {@code nivel} é o nível de agrupamento (0 = mais externo). */
    public record Linha(TipoLinha tipo, int nivel, String rotulo, Map<String, Object> valores) {
    }

    /** Página para a tela; os totais continuam calculados sobre tudo. */
    public List<Linha> pagina(int pagina, int tamanho) {
        int de = (int) Math.min((long) pagina * tamanho, linhas.size());
        return linhas.subList(de, (int) Math.min((long) de + tamanho, linhas.size()));
    }
}
