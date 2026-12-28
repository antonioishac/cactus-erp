package br.com.cactusdigital.erp.bi.service;

import br.com.cactusdigital.erp.bi.dto.MetaVendaRequest;
import br.com.cactusdigital.erp.bi.dto.PainelVendasResponse;
import br.com.cactusdigital.erp.bi.dto.Variacao;
import br.com.cactusdigital.erp.bi.entity.FaturamentoDiario;
import br.com.cactusdigital.erp.bi.entity.MetaVenda;
import br.com.cactusdigital.erp.bi.repository.FaturamentoDiarioRepository;
import br.com.cactusdigital.erp.bi.repository.MetaVendaRepository;
import br.com.cactusdigital.erp.common.security.EscopoEmpresa;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Painel de vendas do mês e cadastro da meta mensal da empresa. */
@Service
@RequiredArgsConstructor
public class PainelVendasService {

    private final FaturamentoDiarioRepository faturamentoRepository;
    private final MetaVendaRepository metaRepository;

    @Transactional(readOnly = true)
    public PainelVendasResponse painel(Long empresaId, LocalDate referencia) {
        EscopoEmpresa.exigir(empresaId);
        LocalDate inicioMes = referencia.withDayOfMonth(1);
        List<FaturamentoDiario> mes = faturamentoRepository.buscar(inicioMes, referencia, empresaId, null);
        List<FaturamentoDiario> anterior = faturamentoRepository.buscar(
                inicioMes.minusMonths(1), mesmoTrechoAnterior(referencia), empresaId, null);
        List<FaturamentoDiario> dia = mes.stream().filter(f -> referencia.equals(f.getDataReferencia())).toList();

        BigDecimal vendido = somar(mes);
        BigDecimal vendidoAnterior = somar(anterior);
        int diasNoMes = referencia.lengthOfMonth();
        BigDecimal projecao = vendido.multiply(BigDecimal.valueOf(diasNoMes))
                .divide(BigDecimal.valueOf(referencia.getDayOfMonth()), 2, RoundingMode.HALF_UP);

        BigDecimal meta = metaRepository.findByEmpresaIdAndMes(empresaId, inicioMes).map(MetaVenda::getValor).orElse(null);
        BigDecimal percentual = null;
        BigDecimal porDia = null;
        if (meta != null) {
            percentual = vendido.multiply(BigDecimal.valueOf(100)).divide(meta, 2, RoundingMode.HALF_UP);
            int restantes = diasNoMes - referencia.getDayOfMonth();
            if (restantes > 0) {
                porDia = meta.subtract(vendido).max(BigDecimal.ZERO)
                        .divide(BigDecimal.valueOf(restantes), 2, RoundingMode.HALF_UP);
            }
        }
        return new PainelVendasResponse(referencia, somar(dia), dia.stream().mapToInt(FaturamentoDiario::getQuantidadeVendas).sum(),
                vendido, vendidoAnterior, Variacao.de(vendido, vendidoAnterior), projecao, meta, percentual, porDia);
    }

    @Transactional
    public void definirMeta(MetaVendaRequest request) {
        EscopoEmpresa.exigir(request.empresaId());
        LocalDate mes = request.mes().withDayOfMonth(1);
        MetaVenda meta = metaRepository.findByEmpresaIdAndMes(request.empresaId(), mes)
                .orElseGet(() -> MetaVenda.builder().empresaId(request.empresaId()).mes(mes).build());
        meta.setValor(request.valor());
        metaRepository.save(meta);
    }

    /** No último dia do mês compara com o mês anterior inteiro. */
    static LocalDate mesmoTrechoAnterior(LocalDate referencia) {
        LocalDate anterior = referencia.minusMonths(1);
        return referencia.getDayOfMonth() == referencia.lengthOfMonth()
                ? anterior.withDayOfMonth(anterior.lengthOfMonth()) : anterior;
    }

    private static BigDecimal somar(List<FaturamentoDiario> linhas) {
        return linhas.stream().map(FaturamentoDiario::getValorLiquido).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
