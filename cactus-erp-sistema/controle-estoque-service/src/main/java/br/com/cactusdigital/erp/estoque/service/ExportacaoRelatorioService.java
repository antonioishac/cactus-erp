package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.common.report.ReportEngine;
import br.com.cactusdigital.erp.estoque.dto.CentralRelatorioRequest;
import br.com.cactusdigital.erp.estoque.entity.ExportacaoRelatorio;
import br.com.cactusdigital.erp.estoque.entity.ExportacaoRelatorio.Frequencia;
import br.com.cactusdigital.erp.estoque.entity.ExportacaoRelatorio.Situacao;
import br.com.cactusdigital.erp.estoque.repository.ExportacaoRelatorioRepository;
import br.com.cactusdigital.erp.estoque.service.CentralRelatorioService.Modelo;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Fila de exportações no próprio banco: sobrevive a reinício e não depende do token do usuário (empresa e permissão
 * de custo ficam gravadas). Supõe uma única instância do serviço.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ExportacaoRelatorioService {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    private final ExportacaoRelatorioRepository repository;
    private final CentralRelatorioService central;
    private final ReportEngine reportEngine;
    private final ObjectMapper json;

    @Scheduled(fixedDelayString = "${cactus.relatorios.exportacao-intervalo-ms:10000}")
    public void processar() {
        for (Long id : repository.vencidas(Instant.now())) {
            repository.findById(id).ifPresent(this::gerar);
        }
    }

    @Scheduled(cron = "0 30 3 * * *")
    @Transactional
    public void limparAvulsas() {
        repository.deleteByFrequenciaIsNullAndGeradoEmBefore(Instant.now().minus(7, ChronoUnit.DAYS));
    }

    private void gerar(ExportacaoRelatorio exportacao) {
        try {
            Modelo modelo = Modelo.valueOf(exportacao.getModelo());
            CentralRelatorioRequest pedido = json.readValue(exportacao.getPedido(), CentralRelatorioRequest.class);
            if (exportacao.getFrequencia() != null) {
                pedido = atualizarPeriodo(pedido, LocalDate.now(FUSO));
            }
            CentralRelatorioService.Execucao e =
                    central.executar(modelo, pedido, exportacao.getEmpresaId(), exportacao.isComCusto());
            exportacao.setConteudo(reportEngine.gerarDinamico(modelo.titulo(), e.filtros(), e.resultado(),
                    exportacao.getFormato()));
            exportacao.setSituacao(Situacao.CONCLUIDO);
            exportacao.setErro(null);
        } catch (RuntimeException ex) {
            log.warn("Falha na exportação {}", exportacao.getId(), ex);
            exportacao.setConteudo(null);
            exportacao.setSituacao(Situacao.ERRO);
            String mensagem = String.valueOf(ex.getMessage());
            exportacao.setErro(mensagem.substring(0, Math.min(mensagem.length(), 500)));
        }
        exportacao.setGeradoEm(Instant.now());
        exportacao.setProximaExecucao(proxima(exportacao.getFrequencia(), ZonedDateTime.now(FUSO)));
        repository.save(exportacao);
    }

    /** O período do agendamento mantém a duração original e passa a terminar ontem. */
    static CentralRelatorioRequest atualizarPeriodo(CentralRelatorioRequest p, LocalDate hoje) {
        if (p.dataFim() == null) {
            return p;
        }
        LocalDate fim = hoje.minusDays(1);
        LocalDate inicio = p.dataInicio() == null ? null
                : fim.minusDays(ChronoUnit.DAYS.between(p.dataInicio(), p.dataFim()));
        return new CentralRelatorioRequest(inicio, fim, p.depositoId(), p.produtoId(), p.consulta(), null, null);
    }

    /** Às 6h do dia seguinte, da semana seguinte ou do mês seguinte. */
    static Instant proxima(Frequencia frequencia, ZonedDateTime agora) {
        if (frequencia == null) {
            return null;
        }
        ZonedDateTime base = agora.toLocalDate().atTime(6, 0).atZone(agora.getZone());
        return (switch (frequencia) {
            case DIARIA -> base.plusDays(1);
            case SEMANAL -> base.plusWeeks(1);
            case MENSAL -> base.plusMonths(1);
        }).toInstant();
    }
}
