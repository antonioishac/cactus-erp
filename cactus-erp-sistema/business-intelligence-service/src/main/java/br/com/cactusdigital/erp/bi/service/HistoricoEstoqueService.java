package br.com.cactusdigital.erp.bi.service;

import br.com.cactusdigital.erp.bi.dto.HistoricoEstoqueResponse;
import br.com.cactusdigital.erp.bi.entity.EstoqueDiario;
import br.com.cactusdigital.erp.bi.repository.EstoqueDiarioRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class HistoricoEstoqueService {

    private final EstoqueDiarioRepository repository;

    public HistoricoEstoqueResponse consultar(Long empresaId, LocalDate de, LocalDate ate) {
        return montar(repository.findByEmpresaIdAndDataReferenciaBetweenOrderByDataReferencia(empresaId, de, ate));
    }

    static HistoricoEstoqueResponse montar(List<EstoqueDiario> linhas) {
        var meses = linhas.stream()
                .collect(Collectors.groupingBy(l -> YearMonth.from(l.getDataReferencia()), LinkedHashMap::new,
                        Collectors.toList()))
                .entrySet().stream().map(mes -> {
                    BigDecimal cmv = mes.getValue().stream().map(EstoqueDiario::getCmv)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    List<BigDecimal> valores = mes.getValue().stream().map(EstoqueDiario::getValorEstoque)
                            .filter(Objects::nonNull).toList();
                    BigDecimal medio = IndicadoresEstoqueService.media(valores);
                    return new HistoricoEstoqueResponse.Mes(mes.getKey().toString(), cmv, medio,
                            IndicadoresEstoqueService.giro(cmv, medio), valores.size());
                }).toList();
        return new HistoricoEstoqueResponse(linhas.stream()
                .map(l -> new HistoricoEstoqueResponse.Dia(l.getDataReferencia(), l.getValorEstoque(), l.getCmv()))
                .toList(), meses);
    }
}
