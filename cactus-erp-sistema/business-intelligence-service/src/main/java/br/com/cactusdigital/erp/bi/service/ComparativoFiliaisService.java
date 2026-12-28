package br.com.cactusdigital.erp.bi.service;

import br.com.cactusdigital.erp.bi.client.EmpresasDoUsuario;
import br.com.cactusdigital.erp.bi.dto.ComparativoFiliaisResponse;
import br.com.cactusdigital.erp.bi.dto.PeriodoResponse;
import br.com.cactusdigital.erp.bi.dto.Variacao;
import br.com.cactusdigital.erp.bi.repository.FaturamentoDiarioRepository;
import br.com.cactusdigital.erp.bi.repository.FaturamentoDimensaoDiarioRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;

/**
 * Única leitura do BI que sai da empresa ativa. A lista de filiais vem SEMPRE do seguranca-service (nunca do pedido):
 * só entra a filial em que o usuário tem BI_CONSULTAR e BI_COMPARAR_FILIAIS. As consultas são nativas porque o
 * filtro de empresa do JPA prenderia o resultado à filial ativa.
 */
@Service
public class ComparativoFiliaisService {

    static final String PERMISSAO = "BI_COMPARAR_FILIAIS";

    private final EmpresasDoUsuario empresasDoUsuario;
    private final FaturamentoDiarioRepository faturamento;
    private final FaturamentoDimensaoDiarioRepository dimensao;
    private final JdbcTemplate cadastroJdbcTemplate;

    public ComparativoFiliaisService(EmpresasDoUsuario empresasDoUsuario, FaturamentoDiarioRepository faturamento,
            FaturamentoDimensaoDiarioRepository dimensao, JdbcTemplate cadastroJdbcTemplate) {
        this.empresasDoUsuario = empresasDoUsuario;
        this.faturamento = faturamento;
        this.dimensao = dimensao;
        this.cadastroJdbcTemplate = cadastroJdbcTemplate;
    }

    public ComparativoFiliaisResponse comparar(LocalDate inicio, LocalDate fim, boolean comCusto) {
        PeriodoResponse periodo = PeriodoResponse.validado(inicio, fim);
        PeriodoResponse anterior = periodo.anterior();
        List<EmpresasDoUsuario.Acesso> acessos = empresasDoUsuario.listar().stream()
                .filter(a -> a.pode("BI_CONSULTAR") && a.pode(PERMISSAO)).toList();
        if (acessos.isEmpty()) {
            return new ComparativoFiliaisResponse(periodo, anterior, List.of());
        }
        List<Long> ids = acessos.stream().map(EmpresasDoUsuario.Acesso::empresaId).distinct().toList();
        Map<Long, Object[]> atual = porEmpresa(faturamento.totaisPorEmpresa(ids, inicio, fim));
        Map<Long, Object[]> antes = porEmpresa(faturamento.totaisPorEmpresa(ids, anterior.inicio(), anterior.fim()));
        Map<Long, Object[]> custos = comCusto ? porEmpresa(dimensao.custoPorEmpresa(ids, inicio, fim)) : Map.of();
        Map<Long, String> nomes = nomes(ids);

        List<ComparativoFiliaisResponse.Filial> filiais = acessos.stream().map(acesso -> {
            Long id = acesso.empresaId();
            Object[] linha = atual.get(id);
            long vendas = linha == null ? 0 : ((Number) linha[1]).longValue();
            BigDecimal valor = linha == null ? BigDecimal.ZERO : (BigDecimal) linha[2];
            BigDecimal valorAnterior = antes.containsKey(id) ? (BigDecimal) antes.get(id)[2] : BigDecimal.ZERO;
            return new ComparativoFiliaisResponse.Filial(id, nomes.getOrDefault(id, "Empresa #" + id), vendas, valor,
                    vendas == 0 ? BigDecimal.ZERO : valor.divide(BigDecimal.valueOf(vendas), 2, RoundingMode.HALF_UP),
                    valorAnterior, Variacao.de(valor, valorAnterior),
                    acesso.pode("CUSTO_CONSULTAR") ? margemPercentual(custos.get(id)) : null);
        }).sorted(Comparator.comparing(ComparativoFiliaisResponse.Filial::valorLiquido).reversed()).toList();
        return new ComparativoFiliaisResponse(periodo, anterior, filiais);
    }

    /** {@code [empresaId, valorCusteado, custo]}. */
    private static BigDecimal margemPercentual(Object[] linha) {
        if (linha == null || linha[1] == null || linha[2] == null || ((BigDecimal) linha[1]).signum() == 0) {
            return null;
        }
        BigDecimal custeado = (BigDecimal) linha[1];
        return custeado.subtract((BigDecimal) linha[2]).multiply(BigDecimal.valueOf(100)).divide(custeado, 2, RoundingMode.HALF_UP);
    }

    private static Map<Long, Object[]> porEmpresa(List<Object[]> linhas) {
        Map<Long, Object[]> mapa = new HashMap<>();
        linhas.forEach(l -> mapa.put(((Number) l[0]).longValue(), l));
        return mapa;
    }

    private Map<Long, String> nomes(List<Long> ids) {
        Map<Long, String> nomes = new HashMap<>();
        cadastroJdbcTemplate.query("SELECT id, COALESCE(NULLIF(nome_fantasia, ''), razao_social) AS nome FROM empresa WHERE id IN ("
                        + String.join(",", java.util.Collections.nCopies(ids.size(), "?")) + ")",
                (RowCallbackHandler) rs -> nomes.put(rs.getLong("id"), rs.getString("nome")), ids.toArray());
        return nomes;
    }
}
