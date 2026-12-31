package br.com.cactusdigital.erp.contabilidade.service;

import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.contabilidade.dto.ContabilizarEventoRequest;
import br.com.cactusdigital.erp.contabilidade.dto.EventoPendenteResponse;
import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.EventoContabilPendente;
import br.com.cactusdigital.erp.contabilidade.repository.EventoContabilPendenteRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Guarda, consulta e ajusta as pendências; quem contabiliza é o {@link RecepcaoEventoContabilService}. */
@Service
@RequiredArgsConstructor
public class EventoPendenteService {

    private final EventoContabilPendenteRepository repository;

    @Transactional(readOnly = true)
    public Page<EventoPendenteResponse> listar(Long empresaId, EventoContabil evento, Pageable pageable) {
        return repository.listar(empresaId, evento, pageable).map(EventoPendenteService::resposta);
    }

    /** Pendências em aberto da empresa, na forma de evento pronto para reenviar. */
    @Transactional(readOnly = true)
    public List<ContabilizarEventoRequest> emAberto(Long empresaId) {
        return repository.findTop500ByEmpresaIdAndCanceladoFalseOrderByDataLancamentoAscIdAsc(empresaId).stream()
                .map(EventoPendenteService::evento).toList();
    }

    @Transactional(readOnly = true)
    public ContabilizarEventoRequest eventoEmAberto(Long id) {
        return evento(buscarEmAberto(id));
    }

    @Transactional
    public void descartar(Long id) {
        buscarEmAberto(id).setCancelado(true);
    }

    /** Trava a pendência da origem (se houver) até o fim da transação corrente. */
    @Transactional
    public Optional<EventoContabilPendente> travar(Long empresaId, EventoContabil evento, Long origemId) {
        return repository.idPorOrigem(empresaId, evento, origemId).flatMap(repository::travar);
    }

    @Transactional
    public void remover(EventoContabilPendente pendente) {
        repository.delete(pendente);
    }

    @Transactional
    public void registrar(ContabilizarEventoRequest request, String motivo) {
        String resumo = motivo.length() > 250 ? motivo.substring(0, 250) : motivo;
        Optional<EventoContabilPendente> existente =
                travar(request.empresaId(), request.evento(), request.origemId());
        if (existente.isPresent()) {
            // os valores guardados podem já refletir uma devolução parcial: só o motivo muda
            existente.get().setMotivo(resumo);
            existente.get().setTentativas(existente.get().getTentativas() + 1);
            return;
        }
        repository.save(EventoContabilPendente.builder()
                .empresaId(request.empresaId())
                .evento(request.evento())
                .origemId(request.origemId())
                .valor(request.valor())
                .dataLancamento(request.dataLancamento())
                .numeroDocumento(request.numeroDocumento())
                .principal(request.principal())
                .juros(request.juros())
                .multa(request.multa())
                .desconto(request.desconto())
                .motivo(resumo)
                .tentativas(1)
                .build());
    }

    /** @return {@code false} se não há pendência dessa origem. */
    @Transactional
    public boolean cancelar(Long empresaId, EventoContabil evento, Long origemId) {
        Optional<EventoContabilPendente> pendente = travar(empresaId, evento, origemId);
        pendente.ifPresent(p -> p.setCancelado(true));
        return pendente.isPresent();
    }

    /** Devolução parcial de um fato ainda não contabilizado: o valor guardado só diminui. */
    @Transactional
    public boolean reduzir(Long empresaId, EventoContabil evento, Long origemId, BigDecimal valorFinal) {
        Optional<EventoContabilPendente> pendente = travar(empresaId, evento, origemId);
        pendente.filter(p -> valorFinal.compareTo(p.getValor()) < 0).ifPresent(p -> {
            if (valorFinal.signum() <= 0) {
                p.setCancelado(true);
                return;
            }
            p.setValor(valorFinal);
            p.setPrincipal(null);
            p.setJuros(null);
            p.setMulta(null);
            p.setDesconto(null);
        });
        return pendente.isPresent();
    }

    private EventoContabilPendente buscarEmAberto(Long id) {
        return repository.findById(id).filter(p -> !p.isCancelado())
                .orElseThrow(() -> NotFoundException.of("Pendência de contabilização", id));
    }

    static ContabilizarEventoRequest evento(EventoContabilPendente p) {
        return new ContabilizarEventoRequest(p.getEmpresaId(), p.getEvento(), p.getOrigemId(), p.getValor(),
                p.getDataLancamento(), p.getNumeroDocumento(), p.getPrincipal(), p.getJuros(), p.getMulta(), p.getDesconto());
    }

    private static EventoPendenteResponse resposta(EventoContabilPendente p) {
        return new EventoPendenteResponse(p.getId(), p.getEmpresaId(), p.getEvento(), p.getOrigemId(), p.getValor(),
                p.getDataLancamento(), p.getNumeroDocumento(), p.getMotivo(), p.getTentativas(), p.getDataAtualizacao());
    }
}
