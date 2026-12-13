package br.com.cactuserp.pdv.service.tef;

import br.com.cactuserp.pdv.entity.PdvTefTransacao;
import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.StatusTef;
import br.com.cactuserp.pdv.entity.StatusVenda;
import br.com.cactuserp.pdv.repository.PdvTefTransacaoRepository;
import br.com.cactuserp.pdv.repository.PdvTotalTipoPagamentoRepository;
import br.com.cactuserp.pdv.repository.PdvVendaCabecalhoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;

/**
 * Resolve transações TEF pendentes (queda de energia/crash/CNF-NCN que falhou). Roda na inicialização do PDV e
 * periodicamente.
 *
 * <p>Regra de decisão para APROVADA: a venda é a fonte da verdade — se o cupom está finalizado e existe pagamento
 * gravado ligado à transação, o cliente pagou e o valor deve ser CONFIRMADO (CNF); caso contrário nenhuma venda
 * depende dela e deve ser DESFEITA (NCN). INICIADA/INCERTA (resultado desconhecido) são resolvidas consultando
 * o host (ver {@link TefTransacaoService#resolverPendente}).
 */
@Service
public class TefPendenciaService {

    private static final Logger LOGGER = LoggerFactory.getLogger(TefPendenciaService.class);

    private final PdvTefTransacaoRepository repository;
    private final TefTransacaoService transacaoService;
    private final ClienteTefProvider provider;
    private final PdvVendaCabecalhoRepository cabecalhoRepository;
    private final PdvTotalTipoPagamentoRepository pagamentoRepository;

    /** Periódico: ignora transações atualizadas há menos disso (podem estar em andamento no caixa). */
    @Value("${cactus.pdv.tef.pendencia.carencia-segundos:120}")
    private long carenciaSegundos = 120;

    public TefPendenciaService(PdvTefTransacaoRepository repository, TefTransacaoService transacaoService,
                               ClienteTefProvider provider, PdvVendaCabecalhoRepository cabecalhoRepository,
                               PdvTotalTipoPagamentoRepository pagamentoRepository) {
        this.repository = repository;
        this.transacaoService = transacaoService;
        this.provider = provider;
        this.cabecalhoRepository = cabecalhoRepository;
        this.pagamentoRepository = pagamentoRepository;
    }

    /** Na subida do processo nada pode estar em andamento: resolve tudo, sem carência. */
    @EventListener(ApplicationReadyEvent.class)
    public void aoIniciar() {
        try {
            int restantes = resolver(LocalDateTime.now().plusSeconds(1));
            if (restantes > 0) {
                LOGGER.warn("TEF: {} transação(ões) pendente(s) após a inicialização — nova tentativa periódica.", restantes);
            }
        } catch (Exception ex) {
            LOGGER.error("Falha ao resolver pendências TEF na inicialização", ex);
        }
    }

    @Scheduled(initialDelayString = "${cactus.pdv.tef.pendencia.intervalo-ms:60000}",
            fixedDelayString = "${cactus.pdv.tef.pendencia.intervalo-ms:60000}")
    public void periodico() {
        try {
            resolver(LocalDateTime.now().minusSeconds(carenciaSegundos));
        } catch (Exception ex) {
            LOGGER.error("Falha ao resolver pendências TEF", ex);
        }
    }

    /** Carência do "resolver agora" manual (curta, mas protege transação de outro terminal em andamento). */
    @Value("${cactus.pdv.tef.pendencia.carencia-manual-segundos:15}")
    private long carenciaManualSegundos = 15;

    /** Situação para o alerta da tela principal. */
    public TefAlertaPendencia alerta() {
        long incertas = repository.countBySituacaoIn(EnumSet.of(StatusTef.INICIADA, StatusTef.INCERTA));
        long aprovadas = repository.countBySituacaoIn(EnumSet.of(StatusTef.APROVADA));
        return new TefAlertaPendencia(incertas, aprovadas, provider.atual().isPresent());
    }

    /** Ação "resolver agora" do operador: resolve as pendentes e devolve quantas continuam pendentes. */
    public int resolverAgora() {
        return resolver(LocalDateTime.now().minusSeconds(carenciaManualSegundos));
    }

    /** Quantas transações exigem ação (para alerta na tela do operador). */
    public long contarPendentes() {
        return repository.countBySituacaoIn(EnumSet.of(StatusTef.INICIADA, StatusTef.INCERTA, StatusTef.APROVADA));
    }

    /**
     * Resolve as pendentes atualizadas antes de {@code limite}.
     *
     * @return quantas continuam pendentes depois da tentativa
     */
    public int resolver(LocalDateTime limite) {
        List<PdvTefTransacao> pendentes = repository.findBySituacaoInAndDataAtualizacaoBefore(
                EnumSet.of(StatusTef.INICIADA, StatusTef.INCERTA, StatusTef.APROVADA), limite);
        if (pendentes.isEmpty()) {
            return 0;
        }
        if (provider.atual().isEmpty()) {
            LOGGER.error("TEF: há {} transação(ões) pendente(s) mas o TEF está desligado (cactus.pdv.tef.modo) — não é possível resolver.",
                    pendentes.size());
            return pendentes.size();
        }
        int restantes = 0;
        for (PdvTefTransacao t : pendentes) {
            try {
                if (!resolverUma(t)) {
                    restantes++;
                }
            } catch (Exception ex) {
                restantes++;
                LOGGER.error("Falha ao resolver transação TEF {}", t.getReferencia(), ex);
            }
        }
        return restantes;
    }

    private boolean resolverUma(PdvTefTransacao t) {
        if (t.getSituacao() == StatusTef.APROVADA) {
            boolean vendida = vendaPagaPelaTransacao(t);
            LOGGER.warn("TEF pendente {} (NSU {}): venda {} -> {}", t.getReferencia(), t.getNsu(),
                    vendida ? "finalizada" : "NÃO finalizada", vendida ? "CNF" : "NCN");
            return vendida ? transacaoService.confirmar(t.getId()) : transacaoService.desfazer(t.getId());
        }
        PdvTefTransacao r = transacaoService.resolverPendente(t);
        LOGGER.warn("TEF incerto {} resolvido para {}", t.getReferencia(), r.getSituacao());
        return !r.getSituacao().pendente();
    }

    private boolean vendaPagaPelaTransacao(PdvTefTransacao t) {
        PdvVendaCabecalho cupom = cabecalhoRepository.findById(t.getIdPdvVendaCabecalho()).orElse(null);
        return cupom != null && cupom.getStatusVenda() == StatusVenda.F && pagamentoRepository.existsByIdPdvTefTransacao(t.getId());
    }
}
