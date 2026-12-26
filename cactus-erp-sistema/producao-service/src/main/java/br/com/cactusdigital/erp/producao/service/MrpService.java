package br.com.cactusdigital.erp.producao.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.producao.client.FontesMrp;
import br.com.cactusdigital.erp.producao.dto.MrpResponse;
import br.com.cactusdigital.erp.producao.entity.FichaTecnica;
import br.com.cactusdigital.erp.producao.entity.OrdemProducao;
import br.com.cactusdigital.erp.producao.entity.SituacaoOrdem;
import br.com.cactusdigital.erp.producao.entity.TipoFicha;
import br.com.cactusdigital.erp.producao.repository.FichaTecnicaRepository;
import br.com.cactusdigital.erp.producao.repository.OrdemProducaoRepository;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MrpService {

    private static final int MAXIMO_ORDENS = 2000;

    private final FichaTecnicaRepository fichas;
    private final OrdemProducaoRepository ordens;
    private final FontesMrp fontes;

    @Transactional(readOnly = true)
    public MrpResponse calcular(Long empresaId) {
        List<String> avisos = new ArrayList<>();
        var vendas = fontes.pedidosVenda(empresaId, avisos);
        Map<Long, BigDecimal> demanda = new HashMap<>(vendas.porProduto());
        Map<Long, BigDecimal> emProducao = new HashMap<>();
        Set<Long> ordensAbertas = new HashSet<>();
        for (SituacaoOrdem situacao : List.of(SituacaoOrdem.PLANEJADA, SituacaoOrdem.LIBERADA, SituacaoOrdem.EM_PRODUCAO)) {
            var pagina = ordens.buscar(empresaId, situacao, null, PageRequest.of(0, MAXIMO_ORDENS));
            if (pagina.hasNext()) {
                avisos.add("Há mais de " + MAXIMO_ORDENS + " ordens " + situacao + ": parte ficou fora.");
            }
            for (OrdemProducao ordem : pagina) {
                ordensAbertas.add(ordem.getId());
                BigDecimal falta = ordem.getQuantidadePlanejada().subtract(ordem.getQuantidadeProduzida()).max(BigDecimal.ZERO);
                emProducao.merge(ordem.getProdutoId(), falta, BigDecimal::add);
                // consumo restante proporcional ao que falta produzir
                BigDecimal proporcao = falta.divide(ordem.getQuantidadePlanejada(), MathContext.DECIMAL64);
                ordem.getMateriais().forEach(m -> demanda.merge(m.getProdutoId(),
                        m.getQuantidadePrevista().multiply(proporcao, MathContext.DECIMAL64), BigDecimal::add));
            }
        }
        Map<Long, BigDecimal> minimos = fontes.minimos(empresaId, avisos);

        Set<Long> produtos = new HashSet<>(demanda.keySet());
        produtos.addAll(minimos.keySet());
        Map<Long, CalculoMrp.Ficha> vigentes = fichasDosNiveis(empresaId, produtos);
        Map<Long, BigDecimal> saldos = produtos.isEmpty() ? Map.of()
                : fontes.disponiveis(empresaId, produtos, vendas.vendasRascunho(), ordensAbertas, avisos);
        var sugestoes = CalculoMrp.calcular(demanda, minimos, saldos, emProducao,
                fontes.comprasPendentes(empresaId, avisos), vigentes);
        if (sugestoes.stream().anyMatch(l -> l.fichaId() == null)) {
            avisos.add("Item sem ficha de produção ativa e vigente é sugerido para compra.");
        }
        return new MrpResponse(sugestoes, avisos);
    }

    /** Desce a estrutura nível a nível; acrescenta a {@code produtos} todos os insumos alcançados. */
    private Map<Long, CalculoMrp.Ficha> fichasDosNiveis(Long empresaId, Set<Long> produtos) {
        Map<Long, CalculoMrp.Ficha> vigentes = new HashMap<>();
        Set<Long> nivel = new HashSet<>(produtos);
        LocalDate hoje = LocalDate.now();
        while (!nivel.isEmpty()) {
            Set<Long> proximo = new HashSet<>();
            fichas.findByEmpresaIdAndProdutoIdInAndSituacao(empresaId, nivel, Situacao.ATIVO).stream()
                    .filter(f -> f.vigenteEm(hoje))
                    // ficha de produção antes da de montagem; entre iguais, a versão mais nova
                    .sorted(Comparator.<FichaTecnica, Boolean>comparing(f -> f.getTipo() != TipoFicha.PRODUCAO)
                            .thenComparing(FichaTecnica::getVersao, Comparator.reverseOrder()))
                    .forEach(f -> vigentes.computeIfAbsent(f.getProdutoId(), produto -> {
                        Map<Long, BigDecimal> itens = new LinkedHashMap<>();
                        f.getItens().forEach(i -> itens.merge(i.getProdutoId(), i.consumoBruto(), BigDecimal::add));
                        itens.keySet().stream().filter(produtos::add).forEach(proximo::add);
                        return new CalculoMrp.Ficha(f.getId(), f.getRendimento(), itens, f.getTipo() == TipoFicha.PRODUCAO);
                    }));
            nivel = proximo;
        }
        return vigentes;
    }
}
