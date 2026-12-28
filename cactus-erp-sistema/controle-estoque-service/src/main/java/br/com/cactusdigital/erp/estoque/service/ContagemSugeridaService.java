package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.estoque.dto.ContagemSugeridaResponse;
import br.com.cactusdigital.erp.estoque.dto.CurvaAbcItemResponse;
import br.com.cactusdigital.erp.estoque.entity.SaldoEstoque;
import br.com.cactusdigital.erp.estoque.repository.EstoqueMovimentoRepository;
import br.com.cactusdigital.erp.estoque.repository.InventarioFisicoItemRepository;
import br.com.cactusdigital.erp.estoque.repository.SaldoEstoqueRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pontua os produtos de um depósito por sinais de erro ou perda, todos tirados do ledger e dos inventários.
 * Quem foi contado há pouco ({@value #DIAS_RECEM_CONTADO} dias) fica fora, salvo com saldo negativo.
 */
@Service
@RequiredArgsConstructor
public class ContagemSugeridaService {

    static final int DIAS_HISTORICO = 365;
    static final int DIAS_AJUSTES = 90;
    static final int DIAS_SEM_CONTAGEM = 90;
    static final int DIAS_RECEM_CONTADO = 7;

    private final SaldoEstoqueRepository saldoRepository;
    private final EstoqueMovimentoRepository movimentoRepository;
    private final InventarioFisicoItemRepository itemRepository;
    private final CurvaAbcService curvaAbcService;
    private final DepositoService depositoService;

    @Transactional(readOnly = true)
    public List<ContagemSugeridaResponse> sugerir(Long depositoId, int limite) {
        EscopoEmpresa.exigir(depositoService.buscarEntidade(depositoId));
        Instant agora = Instant.now();
        Map<Long, Long> divergencias = porProduto(itemRepository.divergenciasDesde(depositoId,
                agora.minus(DIAS_HISTORICO, ChronoUnit.DAYS)));
        Map<Long, Long> ajustes = porProduto(movimentoRepository.ajustesEPerdasDesde(depositoId,
                agora.minus(DIAS_AJUSTES, ChronoUnit.DAYS)));
        Set<Long> contados = itemRepository.produtosContadosDesde(depositoId,
                agora.minus(DIAS_SEM_CONTAGEM, ChronoUnit.DAYS));
        Set<Long> recentes = itemRepository.produtosContadosDesde(depositoId,
                agora.minus(DIAS_RECEM_CONTADO, ChronoUnit.DAYS));
        Map<Long, String> classes = curvaAbcService.calcular(depositoId, SelecaoContagemCiclica.DIAS_CURVA).stream()
                .collect(Collectors.toMap(CurvaAbcItemResponse::produtoId, CurvaAbcItemResponse::classificacao));

        List<ContagemSugeridaResponse> sugestoes = new ArrayList<>();
        for (SaldoEstoque saldo : saldoRepository.findAllByDepositoId(depositoId)) {
            Long produtoId = saldo.getProdutoId();
            boolean negativo = saldo.getQuantidade().signum() < 0;
            if (!negativo && recentes.contains(produtoId)) {
                continue;
            }
            int pontos = 0;
            List<String> motivos = new ArrayList<>();
            if (negativo) {
                pontos += 40;
                motivos.add("Saldo negativo");
            }
            long vezes = divergencias.getOrDefault(produtoId, 0L);
            if (vezes > 0) {
                pontos += (int) Math.min(vezes * 25, 50);
                motivos.add("Divergência em " + vezes + " inventário(s)");
            }
            long lancamentos = ajustes.getOrDefault(produtoId, 0L);
            if (lancamentos > 0) {
                pontos += (int) Math.min(lancamentos * 10, 30);
                motivos.add(lancamentos + " ajuste(s) ou perda(s) em " + DIAS_AJUSTES + " dias");
            }
            String classe = classes.get(produtoId);
            if ("A".equals(classe) || "B".equals(classe)) {
                pontos += "A".equals(classe) ? 15 : 5;
                motivos.add("Curva " + classe);
            }
            // produto zerado e sem nenhum outro sinal não vale a ida até a prateleira
            if (!contados.contains(produtoId) && (saldo.getQuantidade().signum() != 0 || pontos > 0)) {
                pontos += 10;
                motivos.add("Sem contagem há mais de " + DIAS_SEM_CONTAGEM + " dias");
            }
            if (pontos > 0) {
                sugestoes.add(new ContagemSugeridaResponse(produtoId, null, pontos, motivos));
            }
        }
        return sugestoes.stream()
                .sorted(Comparator.comparingInt(ContagemSugeridaResponse::pontos).reversed()
                        .thenComparing(ContagemSugeridaResponse::produtoId))
                .limit(limite)
                .toList();
    }

    private static Map<Long, Long> porProduto(List<Object[]> linhas) {
        return linhas.stream().collect(Collectors.toMap(l -> (Long) l[0], l -> (Long) l[1]));
    }
}
