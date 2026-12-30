package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.security.EscopoEmpresa;
import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.loja.entity.ItemCombo;
import br.com.cactusdigital.erp.loja.entity.OfertaLoja;
import br.com.cactusdigital.erp.loja.entity.TipoOferta;
import br.com.cactusdigital.erp.loja.entity.VarianteProdutoLoja;
import br.com.cactusdigital.erp.loja.repository.PdvOfertaRepository;
import br.com.cactusdigital.erp.loja.repository.VarianteProdutoLojaRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Combos e leve X pague Y indexados pelo produto do ERP; o caixa confere dia e horário. */
@Service
@RequiredArgsConstructor
public class PdvOfertaService {

    public record ItemPdv(Long produtoErpId, int quantidade) {
    }

    public record OfertaPdv(Long id, String nome, TipoOferta tipo, List<Integer> diasSemana, LocalTime horaInicio,
            LocalTime horaFim, LocalDate dataInicio, LocalDate dataFim, BigDecimal precoCombo, Integer pagueQuantidade,
            List<ItemPdv> itens) {
    }

    private final PdvOfertaRepository repository;
    private final VarianteProdutoLojaRepository varianteRepository;

    @Transactional(readOnly = true)
    public List<OfertaPdv> daFilial(Long empresaId) {
        EscopoEmpresa.exigir(empresaId);
        List<OfertaLoja> ofertas = repository.daFilial(empresaId, Situacao.ATIVO, TipoOferta.HORARIO);
        Map<Long, Long> erpPorVariante = varianteRepository
                .findAllById(ofertas.stream().flatMap(o -> o.getItens().stream()).map(ItemCombo::varianteId).distinct().toList())
                .stream()
                .filter(v -> v.getProdutoErpId() != null)
                .collect(Collectors.toMap(VarianteProdutoLoja::getId, VarianteProdutoLoja::getProdutoErpId));
        // Só vai ao caixa a oferta com todos os itens ligados ao cadastro do ERP.
        return ofertas.stream()
                .filter(o -> !o.getItens().isEmpty()
                        && o.getItens().stream().map(i -> erpPorVariante.get(i.varianteId())).allMatch(Objects::nonNull))
                .map(o -> {
                    Map<Long, Integer> itens = new LinkedHashMap<>();
                    o.getItens().forEach(i -> itens.merge(erpPorVariante.get(i.varianteId()), i.quantidade(), Integer::sum));
                    return new OfertaPdv(o.getId(), o.getNome(), o.getTipo(), o.dias(), o.getHoraInicio(), o.getHoraFim(),
                            o.getDataInicio(), o.getDataFim(), o.getPrecoCombo(), o.getPagueQuantidade(),
                            itens.entrySet().stream().map(e -> new ItemPdv(e.getKey(), e.getValue())).toList());
                })
                .toList();
    }
}
