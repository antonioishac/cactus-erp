package br.com.cactuserp.pdv.service.tef;

import br.com.cactuserp.pdv.entity.PdvTefTransacao;
import br.com.cactuserp.pdv.entity.StatusTef;
import br.com.cactuserp.pdv.repository.PdvTefTransacaoRepository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Repositório TEF em memória (via Mockito) + gravador/provider de teste. Sem Spring, sem banco. */
final class TefTestSupport {

    final Map<Long, PdvTefTransacao> banco = new ConcurrentHashMap<>();
    final PdvTefTransacaoRepository repository = mock(PdvTefTransacaoRepository.class);
    final TefTransacaoGravador gravador;
    final ClienteTefSimulado host = new ClienteTefSimulado();
    final ClienteTefProvider provider = mock(ClienteTefProvider.class);
    private final AtomicLong ids = new AtomicLong();

    TefTestSupport() {
        gravador = new TefTransacaoGravador(repository);
        when(repository.saveAndFlush(any())).thenAnswer(inv -> {
            PdvTefTransacao t = inv.getArgument(0);
            if (t.getId() == null) {
                t.setId(ids.incrementAndGet());
            }
            banco.put(t.getId(), t);
            return t;
        });
        when(repository.findById(any())).thenAnswer(inv -> Optional.ofNullable(banco.get((Long) inv.getArgument(0))));
        when(repository.findByIdPdvVendaCabecalhoAndSequenciaOrderByTentativaDesc(any(), any())).thenAnswer(inv ->
                banco.values().stream()
                        .filter(t -> t.getIdPdvVendaCabecalho().equals(inv.getArgument(0)) && t.getSequencia().equals(inv.getArgument(1)))
                        .sorted(Comparator.comparing(PdvTefTransacao::getTentativa).reversed()).toList());
        when(repository.findByIdPdvVendaCabecalhoOrderBySequenciaAscTentativaAsc(any())).thenAnswer(inv ->
                banco.values().stream().filter(t -> t.getIdPdvVendaCabecalho().equals(inv.getArgument(0)))
                        .sorted(Comparator.comparing(PdvTefTransacao::getSequencia).thenComparing(PdvTefTransacao::getTentativa)).toList());
        when(repository.findBySituacaoInAndDataAtualizacaoBefore(any(), any())).thenAnswer(inv -> {
            java.util.Collection<StatusTef> sit = inv.getArgument(0);
            LocalDateTime limite = inv.getArgument(1);
            return new ArrayList<>(banco.values().stream()
                    .filter(t -> sit.contains(t.getSituacao()) && t.getDataAtualizacao().isBefore(limite)).toList());
        });
        when(provider.exigir()).thenReturn(host);
        when(provider.atual()).thenReturn(Optional.of(host));
    }

    TefTransacaoService service() {
        return new TefTransacaoService(repository, gravador, provider);
    }

    List<PdvTefTransacao> todas() {
        return new ArrayList<>(banco.values());
    }
}
