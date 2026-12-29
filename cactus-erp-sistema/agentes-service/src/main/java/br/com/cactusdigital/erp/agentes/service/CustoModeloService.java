package br.com.cactusdigital.erp.agentes.service;

import br.com.cactusdigital.erp.agentes.dto.CustosResponse;
import br.com.cactusdigital.erp.agentes.dto.PrecoModeloRequest;
import br.com.cactusdigital.erp.agentes.entity.AgenteConsumoModelo;
import br.com.cactusdigital.erp.agentes.entity.AgentePrecoModelo;
import br.com.cactusdigital.erp.agentes.repository.AgenteConsumoModeloRepository;
import br.com.cactusdigital.erp.agentes.repository.AgentePrecoModeloRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Custo em R$ por modelo: consumo do mês × preço cadastrado pela empresa (nenhum preço vem pré-preenchido). */
@Service
@RequiredArgsConstructor
public class CustoModeloService {

    private static final BigDecimal MILHAO = BigDecimal.valueOf(1_000_000);

    private final AgentePrecoModeloRepository precos;
    private final AgenteConsumoModeloRepository consumos;

    public CustosResponse doMes(Long empresaId) {
        String mes = YearMonth.now(ZoneOffset.UTC).toString();
        List<AgentePrecoModelo> tabela = precos.findByEmpresaIdOrderByModelo(empresaId);
        Map<String, AgentePrecoModelo> porModelo = tabela.stream()
                .collect(Collectors.toMap(p -> p.getModelo().toLowerCase(), Function.identity()));
        List<CustosResponse.Consumo> itens = consumos.findByEmpresaIdAndMesReferenciaOrderByModelo(empresaId, mes).stream()
                .map(c -> new CustosResponse.Consumo(c.getModelo(), c.getTokensEntrada(), c.getTokensSaida(),
                        custo(c, porModelo.get(c.getModelo().toLowerCase()))))
                .toList();
        BigDecimal total = itens.stream().map(CustosResponse.Consumo::custo).filter(Objects::nonNull)
                .reduce(BigDecimal::add).orElse(null);
        return new CustosResponse(mes, itens, total, itens.stream().anyMatch(i -> i.custo() == null),
                tabela.stream().map(p -> new CustosResponse.Preco(p.getId(), p.getModelo(), p.getPrecoEntradaMilhao(),
                        p.getPrecoSaidaMilhao())).toList());
    }

    /** Cria ou atualiza o preço do modelo. */
    @Transactional
    public CustosResponse salvarPreco(Long empresaId, PrecoModeloRequest pedido) {
        String modelo = pedido.modelo().trim();
        AgentePrecoModelo p = precos.findByEmpresaIdAndModelo(empresaId, modelo)
                .orElseGet(() -> AgentePrecoModelo.builder().empresaId(empresaId).modelo(modelo).build());
        p.setPrecoEntradaMilhao(pedido.precoEntradaMilhao());
        p.setPrecoSaidaMilhao(pedido.precoSaidaMilhao());
        precos.saveAndFlush(p);
        return doMes(empresaId);
    }

    @Transactional
    public void removerPreco(Long empresaId, Long id) {
        precos.findByIdAndEmpresaId(id, empresaId).ifPresent(precos::delete);
    }

    private static BigDecimal custo(AgenteConsumoModelo c, AgentePrecoModelo p) {
        if (p == null) {
            return null;
        }
        return p.getPrecoEntradaMilhao().multiply(BigDecimal.valueOf(c.getTokensEntrada()))
                .add(p.getPrecoSaidaMilhao().multiply(BigDecimal.valueOf(c.getTokensSaida())))
                .divide(MILHAO, 4, RoundingMode.HALF_UP);
    }
}
