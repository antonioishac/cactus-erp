package br.com.cactuserp.pdv.repository;

import br.com.cactuserp.pdv.entity.ProdutoUnidade;
import br.com.cactuserp.pdv.service.dto.PesquisarProdutoDTO;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Consultas de leitura da tela de pesquisa de produto (F11): projeção leve (só as colunas exibidas + sigla da unidade
 * numa única query; a sigla vai em subselect escalar porque um LEFT JOIN com a tabelinha de unidades fazia o
 * MySQL varrer PRODUTO inteiro + filesort mesmo com LIMIT), sempre com LIMIT, usando os índices de {@code V8__produto_indices_pesquisa.sql}.
 * Não hidrata a entidade {@code Produto} (~35 colunas) nem faz uma query por linha.
 *
 * <p>Estratégia de busca (a mais barata primeiro):
 * <ol>
 *   <li>só dígitos → GTIN por prefixo; código de balança, código interno e código de embalagem por igualdade
 *       (índices B-tree). Achado pela embalagem, a linha devolve o próprio código lido (vende o fator);</li>
 *   <li>texto → FULLTEXT em modo booleano com prefixo por palavra ({@code +arroz* +prem*}), índice {@code FT_PRODUTO_BUSCA};</li>
 *   <li>nada achado → {@code LIKE '%termo%'} (comportamento antigo; cobre meio de palavra e palavras curtas/stopwords),
 *       agora com LIMIT.</li>
 * </ol>
 */
@Repository
public class PesquisaProdutoRepository {

    static final String SELECT = """
            SELECT p.ID, p.GTIN, p.CODIGO_BALANCA, p.DESCRICAO_PDV, p.NOME, p.VALOR_VENDA,
                   (SELECT u.SIGLA FROM PRODUTO_UNIDADE u WHERE u.ID = p.ID_PRODUTO_UNIDADE) AS SIGLA
            FROM PRODUTO p
            """;
    private static final String ATIVO = " (p.SITUACAO IS NULL OR p.SITUACAO <> 'I') ";
    private static final Pattern SO_DIGITOS = Pattern.compile("\\d{1,14}");
    private static final Pattern SEPARADOR = Pattern.compile("[^\\p{L}\\p{N}]+");
    /** Palavras menores que isto não entram no índice FULLTEXT do InnoDB (innodb_ft_min_token_size = 3). */
    static final int TAMANHO_MIN_PALAVRA_FT = 3;

    private final JdbcClient jdbc;

    public PesquisaProdutoRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Até {@code limite} linhas (o chamador pede limite+1 para saber se truncou). */
    public List<PesquisarProdutoDTO> pesquisar(String filtro, int limite) {
        String termo = filtro == null ? "" : filtro.trim();
        if (termo.isEmpty()) {
            return listarPrimeiros(limite);
        }
        if (SO_DIGITOS.matcher(termo).matches()) {
            List<PesquisarProdutoDTO> porCodigo = porCodigo(termo, limite);
            if (!porCodigo.isEmpty()) return porCodigo;
        }
        String booleano = montarBooleanoFulltext(termo);
        if (booleano != null) {
            List<PesquisarProdutoDTO> ft = porFulltext(booleano, limite);
            if (!ft.isEmpty()) return ft;
        }
        return porLike(termo, limite);
    }

    List<PesquisarProdutoDTO> listarPrimeiros(int limite) {
        return jdbc.sql(SELECT + " WHERE" + ATIVO + "ORDER BY p.ID LIMIT :lim")
                .param("lim", limite).query(this::linha).list();
    }

    List<PesquisarProdutoDTO> porCodigo(String digitos, int limite) {
        boolean balancaValida = digitos.length() <= 9;
        String embalagem = "SELECT cb.ID_PRODUTO FROM PRODUTO_CODIGO_BARRAS cb WHERE cb.CODIGO = :interno";
        String select = SELECT.replace("AS SIGLA",
                "AS SIGLA, (" + embalagem + " AND cb.ID_PRODUTO = p.ID) AS ID_EMBALAGEM");
        return jdbc.sql(select + " WHERE (p.GTIN LIKE :prefixo OR p.CODIGO_INTERNO = :interno OR p.ID = (" + embalagem + ")"
                        + (balancaValida ? " OR p.CODIGO_BALANCA = :balanca" : "") + ") AND" + ATIVO
                        + "ORDER BY p.ID LIMIT :lim")
                .param("prefixo", digitos + "%").param("interno", digitos).param("lim", limite)
                .params(balancaValida ? Map.of("balanca", Long.parseLong(digitos)) : Map.of())
                .query((rs, n) -> {
                    PesquisarProdutoDTO dto = linha(rs, n);
                    rs.getLong("ID_EMBALAGEM");
                    return rs.wasNull() ? dto : new PesquisarProdutoDTO(dto.id(), digitos, dto.descricao(), dto.unidade(),
                            dto.precoVenda(), dto.vendidoPorPeso());
                }).list();
    }

    List<PesquisarProdutoDTO> porFulltext(String booleano, int limite) {
        return jdbc.sql(SELECT + " WHERE MATCH(p.NOME, p.DESCRICAO, p.DESCRICAO_PDV) AGAINST (:q IN BOOLEAN MODE) AND"
                        + ATIVO + "ORDER BY p.ID LIMIT :lim")
                .param("q", booleano).param("lim", limite).query(this::linha).list();
    }

    List<PesquisarProdutoDTO> porLike(String termo, int limite) {
        String like = "%" + termo.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return jdbc.sql(SELECT + " WHERE (p.DESCRICAO LIKE :l OR p.NOME LIKE :l OR p.DESCRICAO_PDV LIKE :l) AND"
                        + ATIVO + "ORDER BY p.ID LIMIT :lim")
                .param("l", like).param("lim", limite).query(this::linha).list();
    }

    /**
     * {@code "arroz prem 5"} → {@code "+arroz* +prem*"} (palavras de 3+ letras). Palavras curtas não vão para o
     * FULLTEXT; se NENHUMA palavra for longa o bastante devolve {@code null} (cai no LIKE). Operadores do modo
     * booleano digitados pelo operador são descartados (o separador é qualquer caractere não alfanumérico).
     */
    static String montarBooleanoFulltext(String termo) {
        StringBuilder sb = new StringBuilder();
        for (String palavra : SEPARADOR.split(termo.toLowerCase(Locale.ROOT))) {
            if (palavra.length() >= TAMANHO_MIN_PALAVRA_FT) {
                if (!sb.isEmpty()) sb.append(' ');
                sb.append('+').append(palavra).append('*');
            }
        }
        return sb.isEmpty() ? null : sb.toString();
    }

    private PesquisarProdutoDTO linha(ResultSet rs, int n) throws SQLException {
        String gtin = rs.getString("GTIN");
        long balanca = rs.getLong("CODIGO_BALANCA");
        boolean balancaNula = rs.wasNull();
        String codigo = gtin != null && !gtin.isBlank() ? gtin : (balancaNula ? null : String.valueOf(balanca));
        String descPdv = rs.getString("DESCRICAO_PDV");
        String descricao = descPdv != null && !descPdv.isBlank() ? descPdv : rs.getString("NOME");
        String sigla = rs.getString("SIGLA");
        return new PesquisarProdutoDTO(rs.getLong("ID"), codigo, descricao, sigla,
                rs.getBigDecimal("VALOR_VENDA"), ProdutoUnidade.siglaDePeso(sigla));
    }
}
