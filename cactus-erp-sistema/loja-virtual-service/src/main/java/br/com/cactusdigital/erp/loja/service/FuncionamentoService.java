package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.FuncionamentoDto;
import br.com.cactusdigital.erp.loja.entity.FuncionamentoLoja;
import br.com.cactusdigital.erp.loja.entity.Turno;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.FuncionamentoLojaRepository;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Horário de funcionamento. Sem turno cadastrado e sem "fechar agora", a loja está sempre aberta. */
@Service
@RequiredArgsConstructor
public class FuncionamentoService {

    private final FuncionamentoLojaRepository repository;
    private final LojaRepository lojaRepository;
    private final EscopoLoja escopo;

    @Value("${loja.horario.fuso:America/Sao_Paulo}")
    private String fuso;

    public record Estado(boolean aberta, List<Turno> turnos, LocalDateTime proximaAbertura) {
    }

    @Transactional(readOnly = true)
    public FuncionamentoDto consultar(Long lojaId) {
        exigirLoja(lojaId);
        return repository.findByLojaId(lojaId)
                .map(f -> new FuncionamentoDto(f.isFechadaAgora(), f.getTurnos()))
                .orElseGet(() -> new FuncionamentoDto(false, List.of()));
    }

    @Transactional
    public FuncionamentoDto salvar(Long lojaId, FuncionamentoDto request) {
        exigirLoja(lojaId);
        List<Turno> turnos = request.turnos() == null ? List.of() : request.turnos();
        if (turnos.stream().anyMatch(t -> t == null || t.diaSemana() < 1 || t.diaSemana() > 7 || t.abre() == null || t.fecha() == null)) {
            throw new BusinessException(LojaVirtualErrorCode.HORARIO_INVALIDO);
        }
        FuncionamentoLoja f = repository.findByLojaId(lojaId)
                .orElseGet(() -> FuncionamentoLoja.builder().lojaId(lojaId).build());
        f.setFechadaAgora(request.fechadaAgora());
        f.setTurnos(new ArrayList<>(turnos));
        repository.save(f);
        return new FuncionamentoDto(f.isFechadaAgora(), f.getTurnos());
    }

    @Transactional(readOnly = true)
    public Estado estado(Long lojaId) {
        var f = repository.findByLojaId(lojaId);
        List<Turno> turnos = f.map(FuncionamentoLoja::getTurnos).orElseGet(List::of);
        boolean fechada = f.map(FuncionamentoLoja::isFechadaAgora).orElse(false);
        LocalDateTime agora = LocalDateTime.now(ZoneId.of(fuso));
        boolean aberta = !fechada && aberta(turnos, agora);
        return new Estado(aberta, turnos, aberta || fechada ? null : proximaAbertura(turnos, agora));
    }

    static boolean aberta(List<Turno> turnos, LocalDateTime agora) {
        if (turnos.isEmpty()) {
            return true;
        }
        int hoje = agora.getDayOfWeek().getValue();
        int ontem = agora.minusDays(1).getDayOfWeek().getValue();
        var hora = agora.toLocalTime();
        return turnos.stream().anyMatch(t -> {
            boolean viraNoite = !t.fecha().isAfter(t.abre());
            return t.diaSemana() == hoje && !hora.isBefore(t.abre()) && (viraNoite || hora.isBefore(t.fecha()))
                    || viraNoite && t.diaSemana() == ontem && hora.isBefore(t.fecha());
        });
    }

    static LocalDateTime proximaAbertura(List<Turno> turnos, LocalDateTime agora) {
        return turnos.stream()
                .map(t -> {
                    var data = agora.toLocalDate().plusDays((t.diaSemana() - agora.getDayOfWeek().getValue() + 7) % 7);
                    var abre = data.atTime(t.abre());
                    return abre.isAfter(agora) ? abre : abre.plusWeeks(1);
                })
                .min(LocalDateTime::compareTo)
                .orElse(null);
    }

    private void exigirLoja(Long lojaId) {
        if (!lojaRepository.existsById(lojaId)) {
            throw NotFoundException.of("Loja", lojaId);
        }
        escopo.exigir(lojaId);
    }
}
