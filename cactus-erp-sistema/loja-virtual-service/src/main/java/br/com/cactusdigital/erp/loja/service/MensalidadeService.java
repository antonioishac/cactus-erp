package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.GerarMensalidadesResponse;
import br.com.cactusdigital.erp.loja.dto.MensalidadeResponse;
import br.com.cactusdigital.erp.loja.entity.EventoNotificacao;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.MensalidadeLoja;
import br.com.cactusdigital.erp.loja.entity.PlanoAssinatura;
import br.com.cactusdigital.erp.loja.entity.SituacaoAssinatura;
import br.com.cactusdigital.erp.loja.entity.SituacaoMensalidade;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import br.com.cactusdigital.erp.loja.repository.MensalidadeLojaRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Mensalidade do plano da loja (E9), sem gateway: a plataforma gera a cobrança do mês, dá baixa quando o pagamento
 * chega e, se {@code inadimplencia-dias} &gt; 0, passa a loja a {@code INADIMPLENTE} (que tira a vitrine do ar)
 * quando há mensalidade aberta vencida há mais que isso. Pagar ou cancelar a última aberta vencida reativa a loja.
 * Valores por plano e dia de vencimento são configuráveis; o padrão (99/199/399, dia 10) é suposição a confirmar.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MensalidadeService {

    private final MensalidadeLojaRepository repository;
    private final LojaRepository lojaRepository;
    private final EscopoLoja escopo;
    private final MensalidadeAvisoService aviso;

    @Value("${cactus.loja.mensalidade.valor.basico:99.00}")
    private BigDecimal valorBasico;
    @Value("${cactus.loja.mensalidade.valor.intermediario:199.00}")
    private BigDecimal valorIntermediario;
    @Value("${cactus.loja.mensalidade.valor.premium:399.00}")
    private BigDecimal valorPremium;
    @Value("${cactus.loja.mensalidade.dia-vencimento:10}")
    private int diaVencimento;
    /** Dias de atraso para suspender a loja; 0 = nunca suspende sozinho. */
    @Value("${cactus.loja.mensalidade.inadimplencia-dias:0}")
    private int inadimplenciaDias;

    BigDecimal valorDoPlano(PlanoAssinatura plano) {
        return switch (plano) {
            case BASICO -> valorBasico;
            case INTERMEDIARIO -> valorIntermediario;
            case PREMIUM -> valorPremium;
        };
    }

    @Transactional(readOnly = true)
    public Page<MensalidadeResponse> listar(Long lojaId, SituacaoMensalidade situacao, Pageable pageable) {
        return repository.buscar(escopo.resolver(lojaId), situacao, pageable).map(this::paraResposta);
    }

    /** Cria a mensalidade da competência para cada loja ativa que ainda não tem; pode ser repetido sem duplicar. */
    @Transactional
    public GerarMensalidadesResponse gerar(YearMonth competencia) {
        escopo.exigirStaff();
        YearMonth atual = YearMonth.now();
        if (competencia.isBefore(atual) || competencia.isAfter(atual.plusMonths(1))) {
            throw new BusinessException(LojaVirtualErrorCode.MENSALIDADE_COMPETENCIA_INVALIDA);
        }
        String chave = competencia.toString();
        LocalDate vencimento = competencia.atDay(Math.min(Math.max(diaVencimento, 1), competencia.lengthOfMonth()));
        int geradas = 0;
        for (Loja loja : lojaRepository.findAll()) {
            BigDecimal valor = valorDoPlano(loja.getPlanoAssinatura());
            boolean cobravel = loja.getSituacao() == Situacao.ATIVO
                    && loja.getSituacaoAssinatura() != SituacaoAssinatura.CANCELADA
                    && valor.signum() > 0
                    && (loja.getDataInicioAssinatura() == null
                            || !loja.getDataInicioAssinatura().isAfter(competencia.atEndOfMonth()));
            if (!cobravel || repository.existsByLojaIdAndCompetencia(loja.getId(), chave)) {
                continue;
            }
            MensalidadeLoja nova = repository.save(MensalidadeLoja.builder().lojaId(loja.getId()).competencia(chave)
                    .plano(loja.getPlanoAssinatura()).valor(valor).vencimento(vencimento).build());
            aviso.registrar(nova, loja, EventoNotificacao.MENSALIDADE_GERADA);
            geradas++;
        }
        log.info("Mensalidades {} geradas: {}", chave, geradas);
        return new GerarMensalidadesResponse(chave, geradas);
    }

    @Transactional
    public MensalidadeResponse baixar(Long id, LocalDate dataPagamento) {
        MensalidadeLoja m = abertaDaPlataforma(id);
        if (dataPagamento != null && dataPagamento.isAfter(LocalDate.now())) {
            throw new BusinessException(LojaVirtualErrorCode.MENSALIDADE_DATA_PAGAMENTO_INVALIDA);
        }
        m.setSituacaoCobranca(SituacaoMensalidade.PAGA);
        m.setDataPagamento(dataPagamento != null ? dataPagamento : LocalDate.now());
        repository.flush();
        reativarSeEmDia(m);
        return paraResposta(m);
    }

    @Transactional
    public MensalidadeResponse cancelar(Long id) {
        MensalidadeLoja m = abertaDaPlataforma(id);
        m.setSituacaoCobranca(SituacaoMensalidade.CANCELADA);
        repository.flush();
        reativarSeEmDia(m);
        return paraResposta(m);
    }

    /** Suspende lojas com mensalidade aberta vencida há mais de {@code inadimplencia-dias}; devolve quantas. */
    @Transactional
    public int suspenderInadimplentes(LocalDate hoje) {
        if (inadimplenciaDias <= 0) {
            return 0;
        }
        int suspensas = 0;
        for (Long lojaId : repository.lojasComAtrasoAntesDe(hoje.minusDays(inadimplenciaDias))) {
            Loja loja = lojaRepository.findById(lojaId).orElse(null);
            if (loja != null && loja.getSituacaoAssinatura() == SituacaoAssinatura.ATIVA) {
                loja.setSituacaoAssinatura(SituacaoAssinatura.INADIMPLENTE);
                suspensas++;
                log.warn("Loja {} suspensa por mensalidade em atraso", lojaId);
            }
        }
        return suspensas;
    }

    private MensalidadeLoja abertaDaPlataforma(Long id) {
        escopo.exigirStaff();
        MensalidadeLoja m = repository.findById(id).orElseThrow(() -> NotFoundException.of("Mensalidade", id));
        if (m.getSituacaoCobranca() != SituacaoMensalidade.ABERTA) {
            throw new BusinessException(LojaVirtualErrorCode.MENSALIDADE_SITUACAO_INVALIDA);
        }
        return m;
    }

    /**
     * Loja suspensa volta a ficar ativa quando a mensalidade baixada/cancelada era uma das que passaram da carência
     * (a causa provável da suspensão) e não resta outra. Mexer numa mensalidade em dia não reativa suspensão manual.
     */
    private void reativarSeEmDia(MensalidadeLoja m) {
        Long lojaId = m.getLojaId();
        LocalDate limite = LocalDate.now().minusDays(Math.max(inadimplenciaDias, 0));
        if (!m.getVencimento().isBefore(limite)) {
            return;
        }
        lojaRepository.findById(lojaId)
                .filter(l -> l.getSituacaoAssinatura() == SituacaoAssinatura.INADIMPLENTE)
                .filter(l -> !repository.existsByLojaIdAndSituacaoCobrancaAndVencimentoBefore(
                        lojaId, SituacaoMensalidade.ABERTA, limite))
                .ifPresent(l -> l.setSituacaoAssinatura(SituacaoAssinatura.ATIVA));
    }

    private MensalidadeResponse paraResposta(MensalidadeLoja m) {
        return new MensalidadeResponse(m.getId(), m.getLojaId(), m.getCompetencia(), m.getPlano(), m.getValor(),
                m.getVencimento(), m.getSituacaoCobranca(), m.getDataPagamento());
    }
}
