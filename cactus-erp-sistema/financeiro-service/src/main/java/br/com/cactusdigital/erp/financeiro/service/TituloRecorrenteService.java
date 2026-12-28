package br.com.cactusdigital.erp.financeiro.service;

import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.financeiro.dto.ContaPagarRequest;
import br.com.cactusdigital.erp.financeiro.dto.ContaReceberRequest;
import br.com.cactusdigital.erp.financeiro.dto.TipoTituloRelatorio;
import br.com.cactusdigital.erp.financeiro.dto.TituloRecorrenteDtos.GerarRequest;
import br.com.cactusdigital.erp.financeiro.dto.TituloRecorrenteDtos.GerarResponse;
import br.com.cactusdigital.erp.financeiro.dto.TituloRecorrenteDtos.Request;
import br.com.cactusdigital.erp.financeiro.dto.TituloRecorrenteDtos.Response;
import br.com.cactusdigital.erp.financeiro.entity.TituloRecorrente;
import br.com.cactusdigital.erp.financeiro.entity.TituloRecorrenteGeracao;
import br.com.cactusdigital.erp.financeiro.repository.TituloRecorrenteGeracaoRepository;
import br.com.cactusdigital.erp.financeiro.repository.TituloRecorrenteRepository;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lançamentos recorrentes: um título por modelo e por competência, gerado a pedido ou pelo agendamento. */
@Service
@RequiredArgsConstructor
public class TituloRecorrenteService {

    private final TituloRecorrenteRepository repository;
    private final TituloRecorrenteGeracaoRepository geracaoRepository;
    private final ContaPagarService contaPagarService;
    private final ContaReceberService contaReceberService;

    @Transactional(readOnly = true)
    public List<Response> listar(Long empresaId) {
        return repository.findByEmpresaIdOrderByDescricaoAsc(empresaId).stream().map(TituloRecorrenteService::resposta).toList();
    }

    @Transactional
    public Response criar(Request request) {
        TituloRecorrente modelo = TituloRecorrente.builder().empresaId(request.empresaId()).build();
        aplicar(modelo, request);
        return resposta(repository.save(modelo));
    }

    /** Vale para as próximas gerações; título já gerado não muda. */
    @Transactional
    public Response atualizar(Long id, Request request) {
        TituloRecorrente modelo = repository.findById(id)
                .orElseThrow(() -> NotFoundException.of("Lançamento recorrente", id));
        aplicar(modelo, request);
        return resposta(modelo);
    }

    @Transactional
    public GerarResponse gerar(GerarRequest request) {
        YearMonth mes = request.competencia();
        LocalDate competencia = mes.atDay(1);
        int gerados = 0;
        int jaExistentes = 0;
        for (TituloRecorrente modelo : repository.findByEmpresaIdAndAtivoTrueOrderById(request.empresaId())) {
            if (competencia.isBefore(modelo.getInicio())
                    || (modelo.getFim() != null && competencia.isAfter(modelo.getFim()))) {
                continue;
            }
            if (geracaoRepository.existsByRecorrenteIdAndCompetencia(modelo.getId(), competencia)) {
                jaExistentes++;
                continue;
            }
            geracaoRepository.save(TituloRecorrenteGeracao.builder()
                    .empresaId(modelo.getEmpresaId())
                    .recorrenteId(modelo.getId())
                    .competencia(competencia)
                    .tituloId(criarTitulo(modelo, mes))
                    .build());
            gerados++;
        }
        return new GerarResponse(gerados, jaExistentes);
    }

    private Long criarTitulo(TituloRecorrente m, YearMonth mes) {
        LocalDate vencimento = mes.atDay(Math.min(m.getDiaVencimento(), mes.lengthOfMonth()));
        String documento = "REC-" + m.getId() + "-" + mes.format(DateTimeFormatter.ofPattern("yyyyMM"));
        if (m.getTipo() == TipoTituloRelatorio.PAGAR) {
            return contaPagarService.criar(new ContaPagarRequest(m.getEmpresaId(), m.getPessoaId(),
                    m.getNaturezaFinanceiraId(), m.getTipoDocumentoId(), null, documento, m.getDescricao(),
                    mes.atDay(1), vencimento, null, null, null, null, m.getValor())).id();
        }
        return contaReceberService.criar(new ContaReceberRequest(m.getEmpresaId(), m.getPessoaId(),
                m.getNaturezaFinanceiraId(), m.getTipoDocumentoId(), null, documento, m.getDescricao(),
                mes.atDay(1), vencimento, null, null, null, null, m.getValor())).id();
    }

    private static void aplicar(TituloRecorrente m, Request r) {
        m.setTipo(r.tipo());
        m.setPessoaId(r.pessoaId());
        m.setNaturezaFinanceiraId(r.naturezaFinanceiraId());
        m.setTipoDocumentoId(r.tipoDocumentoId());
        m.setDescricao(r.descricao().trim());
        m.setValor(r.valor());
        m.setDiaVencimento(r.diaVencimento());
        m.setInicio(r.inicio().atDay(1));
        m.setFim(r.fim() == null ? null : r.fim().atDay(1));
        m.setAtivo(r.ativo());
    }

    private static Response resposta(TituloRecorrente m) {
        return new Response(m.getId(), m.getTipo(), m.getPessoaId(), m.getNaturezaFinanceiraId(), m.getTipoDocumentoId(),
                m.getDescricao(), m.getValor(), m.getDiaVencimento(), YearMonth.from(m.getInicio()),
                m.getFim() == null ? null : YearMonth.from(m.getFim()), m.isAtivo());
    }
}
