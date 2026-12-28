package br.com.cactusdigital.erp.crm.service;

import br.com.cactusdigital.erp.crm.entity.EscopoCrm;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.crm.dto.FunilEstagioResponse;
import br.com.cactusdigital.erp.crm.dto.MotivoPerdaResumoResponse;
import br.com.cactusdigital.erp.crm.dto.MoverEstagioRequest;
import br.com.cactusdigital.erp.crm.dto.PrevisaoFunilResponse;
import br.com.cactusdigital.erp.crm.entity.CategoriaPerda;
import br.com.cactusdigital.erp.crm.dto.OportunidadeRequest;
import br.com.cactusdigital.erp.crm.dto.OportunidadeResponse;
import br.com.cactusdigital.erp.crm.entity.EstagioFunil;
import br.com.cactusdigital.erp.crm.entity.Lead;
import br.com.cactusdigital.erp.crm.entity.Oportunidade;
import br.com.cactusdigital.erp.crm.entity.SituacaoOportunidade;
import br.com.cactusdigital.erp.crm.entity.TipoEncerramentoFunil;
import br.com.cactusdigital.erp.crm.exception.CrmErrorCode;
import br.com.cactusdigital.erp.crm.mapper.CrmMapper;
import br.com.cactusdigital.erp.crm.repository.OportunidadeRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.Objects;
import java.util.TreeMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Oportunidade — {@code ABERTA} até ser movida pra um {@link EstagioFunil} com
 * {@code tipoEncerramento} {@code GANHO}/{@code PERDIDO} ({@link #moverEstagio}), que
 * dispara o fechamento automático (mesmo espírito de arrastar um card pra coluna
 * "Ganho"/"Perdido" num Kanban). Depois de fechada, não move mais de estágio (ver
 * {@link CrmErrorCode#OPORTUNIDADE_JA_FECHADA}) — para voltar ao funil existe {@link #reabrir},
 * que exige papel de gerência.
 */
@Service
@RequiredArgsConstructor
public class OportunidadeService {

    private final OportunidadeRepository repository;
    private final EstagioFunilService estagioFunilService;
    private final LeadService leadService;
    private final CrmMapper mapper;

    @Transactional(readOnly = true)
    public Page<OportunidadeResponse> listar(Pageable pageable) {
        return repository.findAll(pageable).map(mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public OportunidadeResponse buscarPorId(Long id) {
        return mapper.toResponse(buscarEntidade(id));
    }

    /** Visão Kanban: colunas na ordem do funil, cada uma com as oportunidades ABERTAS nela e o valor estimado somado. */
    @Transactional(readOnly = true)
    public List<FunilEstagioResponse> visaoFunil() {
        List<EstagioFunil> estagios = estagioFunilService.listarEntidadesOrdenado();
        List<Oportunidade> abertas = repository.findBySituacaoOrderByEstagioFunil_OrdemAsc(SituacaoOportunidade.ABERTA);
        Map<Long, List<Oportunidade>> porEstagio = abertas.stream()
                .collect(Collectors.groupingBy(o -> o.getEstagioFunil().getId()));

        return estagios.stream()
                .map(estagio -> {
                    List<Oportunidade> doEstagio = porEstagio.getOrDefault(estagio.getId(), List.of());
                    return new FunilEstagioResponse(
                            estagio.getId(), estagio.getNome(), estagio.getOrdem(), somaValor(doEstagio), somaPonderada(doEstagio),
                            doEstagio.stream().map(mapper::toResponse).toList());
                })
                .toList();
    }

    /** Pipeline aberto por mês de fechamento previsto; o valor ponderado é valor × probabilidade (sem probabilidade conta zero). */
    @Transactional(readOnly = true)
    public List<PrevisaoFunilResponse> previsao() {
        Map<String, List<Oportunidade>> porMes = repository.findBySituacaoOrderByEstagioFunil_OrdemAsc(SituacaoOportunidade.ABERTA).stream()
                .collect(Collectors.groupingBy(o -> o.getDataPrevisaoFechamento() == null ? ""
                        : YearMonth.from(o.getDataPrevisaoFechamento()).toString(), TreeMap::new, Collectors.toList()));
        return porMes.entrySet().stream()
                .map(e -> new PrevisaoFunilResponse(
                        e.getKey().isEmpty() ? null : e.getKey(),
                        e.getValue().size(),
                        e.getValue().stream().filter(o -> o.getProbabilidadePercentual() == null).count(),
                        somaValor(e.getValue()),
                        somaPonderada(e.getValue())))
                .toList();
    }

    /** Perdas por categoria no período (datas de fechamento, inclusivas); sem datas considera todas. */
    @Transactional(readOnly = true)
    public List<MotivoPerdaResumoResponse> perdas(LocalDate de, LocalDate ate) {
        ZoneId fuso = ZoneId.of("America/Sao_Paulo");
        Instant inicio = de == null ? null : de.atStartOfDay(fuso).toInstant();
        Instant fim = ate == null ? null : ate.plusDays(1).atStartOfDay(fuso).toInstant();
        Map<CategoriaPerda, List<Oportunidade>> porCategoria = repository
                .findBySituacaoOrderByEstagioFunil_OrdemAsc(SituacaoOportunidade.PERDIDA).stream()
                .filter(o -> inicio == null || (o.getDataFechamento() != null && !o.getDataFechamento().isBefore(inicio)))
                .filter(o -> fim == null || (o.getDataFechamento() != null && o.getDataFechamento().isBefore(fim)))
                .collect(Collectors.groupingBy(o -> o.getCategoriaPerda() == null ? CategoriaPerda.OUTRO : o.getCategoriaPerda()));
        return porCategoria.entrySet().stream()
                .map(e -> new MotivoPerdaResumoResponse(e.getKey(), e.getValue().size(), somaValor(e.getValue())))
                .sorted(Comparator.comparingLong(MotivoPerdaResumoResponse::quantidade).reversed()
                        .thenComparing(MotivoPerdaResumoResponse::categoria))
                .toList();
    }

    /** Guarda o orçamento criado no vendas-service para esta oportunidade (substitui o anterior). */
    @Transactional
    public OportunidadeResponse vincularOrcamento(Long id, Long orcamentoId) {
        Oportunidade oportunidade = bloquear(id);
        if (oportunidade.getSituacao() == SituacaoOportunidade.PERDIDA) {
            throw new ConflictException(CrmErrorCode.ORCAMENTO_OPORTUNIDADE_PERDIDA);
        }
        oportunidade.setOrcamentoId(orcamentoId);
        return mapper.toResponse(oportunidade);
    }

    private static BigDecimal somaValor(List<Oportunidade> oportunidades) {
        return oportunidades.stream()
                .map(Oportunidade::getValorEstimado)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal somaPonderada(List<Oportunidade> oportunidades) {
        return oportunidades.stream()
                .filter(o -> o.getValorEstimado() != null && o.getProbabilidadePercentual() != null)
                .map(o -> o.getValorEstimado().multiply(o.getProbabilidadePercentual()).movePointLeft(2))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    @Transactional
    public OportunidadeResponse criar(OportunidadeRequest request) {
        EstagioFunil estagio = estagioFunilService.buscarEntidade(request.estagioFunilId());
        Lead lead = request.leadId() != null ? leadService.buscarEntidade(request.leadId()) : null;

        Oportunidade oportunidade = Oportunidade.builder()
                .empresaId(lead != null ? lead.getEmpresaId() : EscopoCrm.empresaDoUsuario())
                .lead(lead)
                .clienteId(request.clienteId())
                .vendedorId(request.vendedorId())
                .nome(request.nome())
                .valorEstimado(request.valorEstimado())
                .probabilidadePercentual(request.probabilidadePercentual())
                .dataPrevisaoFechamento(request.dataPrevisaoFechamento())
                .estagioFunil(estagio)
                .observacao(request.observacao())
                .build();
        return mapper.toResponse(repository.save(oportunidade));
    }

    @Transactional
    public OportunidadeResponse atualizar(Long id, OportunidadeRequest request) {
        Oportunidade oportunidade = bloquear(id);
        oportunidade.setClienteId(request.clienteId());
        oportunidade.setVendedorId(request.vendedorId());
        oportunidade.setNome(request.nome());
        oportunidade.setValorEstimado(request.valorEstimado());
        oportunidade.setProbabilidadePercentual(request.probabilidadePercentual());
        oportunidade.setDataPrevisaoFechamento(request.dataPrevisaoFechamento());
        oportunidade.setObservacao(request.observacao());
        if (request.leadId() != null) {
            oportunidade.setLead(leadService.buscarEntidade(request.leadId()));
        }
        return mapper.toResponse(oportunidade);
    }

    @Transactional
    public void excluir(Long id) {
        repository.delete(buscarEntidade(id));
    }

    /**
     * Move a oportunidade pra outro estágio — se o destino tem {@code tipoEncerramento}
     * {@code GANHO}/{@code PERDIDO}, fecha automaticamente (situação + data de
     * fechamento). {@code PERDIDO} exige {@code motivoPerda} no request.
     */
    @Transactional
    public OportunidadeResponse moverEstagio(Long id, MoverEstagioRequest request) {
        Oportunidade oportunidade = bloquear(id);
        if (oportunidade.getSituacao() != SituacaoOportunidade.ABERTA) {
            throw new ConflictException(CrmErrorCode.OPORTUNIDADE_JA_FECHADA);
        }

        EstagioFunil estagioDestino = estagioFunilService.buscarEntidade(request.estagioFunilId());
        oportunidade.setEstagioFunil(estagioDestino);

        if (estagioDestino.getTipoEncerramento() == TipoEncerramentoFunil.GANHO) {
            oportunidade.setSituacao(SituacaoOportunidade.GANHA);
            oportunidade.setDataFechamento(Instant.now());
        } else if (estagioDestino.getTipoEncerramento() == TipoEncerramentoFunil.PERDIDO) {
            if (request.motivoPerda() == null || request.motivoPerda().isBlank()) {
                throw new BusinessException(CrmErrorCode.MOTIVO_PERDA_OBRIGATORIO);
            }
            oportunidade.setSituacao(SituacaoOportunidade.PERDIDA);
            oportunidade.setMotivoPerda(request.motivoPerda());
            oportunidade.setCategoriaPerda(request.categoriaPerda() != null ? request.categoriaPerda() : CategoriaPerda.OUTRO);
            oportunidade.setDataFechamento(Instant.now());
        }

        return mapper.toResponse(oportunidade);
    }

    /** Volta uma oportunidade ganha/perdida para o funil, num estágio que não encerra. */
    @Transactional
    public OportunidadeResponse reabrir(Long id, Long estagioFunilId) {
        Oportunidade oportunidade = bloquear(id);
        if (oportunidade.getSituacao() == SituacaoOportunidade.ABERTA) {
            throw new ConflictException(CrmErrorCode.OPORTUNIDADE_NAO_FECHADA);
        }
        EstagioFunil destino = estagioFunilService.buscarEntidade(estagioFunilId);
        if (destino.getTipoEncerramento() == TipoEncerramentoFunil.GANHO
                || destino.getTipoEncerramento() == TipoEncerramentoFunil.PERDIDO) {
            throw new BusinessException(CrmErrorCode.REABERTURA_EXIGE_ESTAGIO_ABERTO);
        }
        oportunidade.setEstagioFunil(destino);
        oportunidade.setSituacao(SituacaoOportunidade.ABERTA);
        oportunidade.setMotivoPerda(null);
        oportunidade.setCategoriaPerda(null);
        oportunidade.setDataFechamento(null);
        return mapper.toResponse(oportunidade);
    }

    /** Trava o registro: a situação conferida é a mesma que será gravada. */
    private Oportunidade bloquear(Long id) {
        return repository.buscarParaAtualizar(id).orElseThrow(() -> NotFoundException.of("Oportunidade", id));
    }

    Oportunidade buscarEntidade(Long id) {
        return repository.findById(id).orElseThrow(() -> NotFoundException.of("Oportunidade", id));
    }
}
