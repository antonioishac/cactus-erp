package br.com.cactusdigital.erp.producao.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.producao.dto.OndeUsadoResponse;
import br.com.cactusdigital.erp.producao.entity.FichaTecnica;
import br.com.cactusdigital.erp.producao.entity.FichaTecnicaItem;
import br.com.cactusdigital.erp.producao.repository.FichaTecnicaRepository;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BinaryOperator;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Implosão da estrutura: quais produtos consomem um insumo, direta ou indiretamente. */
@Service
@RequiredArgsConstructor
public class OndeUsadoService {

    private final FichaTecnicaRepository repository;

    /** Considera, por produto, a maior versão ativa e vigente — a mesma que o custo explode. */
    @Transactional(readOnly = true)
    public List<OndeUsadoResponse> consultar(Long empresaId, Long insumoId) {
        LocalDate hoje = LocalDate.now();
        Map<Long, FichaTecnica> fichas = repository.findByEmpresaIdAndSituacao(empresaId, Situacao.ATIVO).stream()
                .filter(f -> f.vigenteEm(hoje))
                .collect(Collectors.toMap(FichaTecnica::getProdutoId, f -> f,
                        BinaryOperator.maxBy(Comparator.comparingInt(FichaTecnica::getVersao))));
        Map<Long, BigDecimal> consumos = new HashMap<>();
        List<OndeUsadoResponse> resultado = new ArrayList<>();
        for (FichaTecnica f : fichas.values()) {
            BigDecimal consumo = consumo(f.getProdutoId(), insumoId, fichas, consumos);
            if (consumo.signum() > 0) {
                boolean direto = f.getItens().stream().anyMatch(i -> i.getProdutoId().equals(insumoId));
                resultado.add(new OndeUsadoResponse(f.getId(), f.getProdutoId(), f.getDescricao(), f.getVersao(),
                        f.getTipo(), direto, consumo.setScale(6, RoundingMode.HALF_UP)));
            }
        }
        resultado.sort(Comparator.comparing(OndeUsadoResponse::direto).reversed()
                .thenComparing(OndeUsadoResponse::descricao));
        return resultado;
    }

    private BigDecimal consumo(Long produtoId, Long insumoId, Map<Long, FichaTecnica> fichas,
            Map<Long, BigDecimal> consumos) {
        BigDecimal conhecido = consumos.get(produtoId);
        if (conhecido != null) {
            return conhecido;
        }
        consumos.put(produtoId, BigDecimal.ZERO); // corta ciclo que tenha escapado da validação
        FichaTecnica ficha = fichas.get(produtoId);
        BigDecimal total = BigDecimal.ZERO;
        if (ficha != null) {
            for (FichaTecnicaItem item : ficha.getItens()) {
                BigDecimal porItem = item.getProdutoId().equals(insumoId) ? BigDecimal.ONE
                        : consumo(item.getProdutoId(), insumoId, fichas, consumos);
                total = total.add(item.consumoBruto().multiply(porItem)
                        .divide(ficha.getRendimento(), MathContext.DECIMAL64));
            }
        }
        consumos.put(produtoId, total);
        return total;
    }
}
