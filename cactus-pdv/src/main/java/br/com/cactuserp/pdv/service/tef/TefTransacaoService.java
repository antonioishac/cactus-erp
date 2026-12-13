package br.com.cactuserp.pdv.service.tef;

import br.com.cactuserp.pdv.entity.PdvTefTransacao;
import br.com.cactuserp.pdv.entity.StatusTef;
import br.com.cactuserp.pdv.entity.TipoTransacaoTef;
import br.com.cactuserp.pdv.repository.PdvTefTransacaoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Ciclo de vida de uma transação TEF: autorizar, confirmar (CNF), desfazer (NCN), cancelar (CNC) e resolver
 * resultados incertos. NÃO é {@code @Transactional}: cada passo é gravado e commitado na hora pelo
 * {@link TefTransacaoGravador}, antes e depois de falar com o host, para a recuperação pós-crash ser possível.
 *
 * <p>Invariantes: (1) a linha INICIADA existe antes da chamada ao TEF; (2) timeout/erro nunca vira "negada" sem
 * consultar o host — vira INCERTA e é desfeita; (3) APROVADA sem CNF/NCN é pendência que o
 * {@link TefPendenciaService} resolve; (4) aprovação sem NSU é tratada como resultado incerto.
 */
@Service
public class TefTransacaoService {

    private static final Logger LOGGER = LoggerFactory.getLogger(TefTransacaoService.class);

    private final PdvTefTransacaoRepository repository;
    private final TefTransacaoGravador gravador;
    private final ClienteTefProvider provider;

    public TefTransacaoService(PdvTefTransacaoRepository repository, TefTransacaoGravador gravador, ClienteTefProvider provider) {
        this.repository = repository;
        this.gravador = gravador;
        this.provider = provider;
    }

    // ------------------------------------------------------------------ autorizar

    /**
     * Pede a autorização. Devolve a transação já persistida; o chamador DEVE checar a situação (só
     * {@link StatusTef#APROVADA} autoriza seguir com a venda). Reentrada: se já existe transação APROVADA e não
     * resolvida para o mesmo cupom/sequência/valor/tipo, devolve a mesma sem cobrar de novo.
     */
    public PdvTefTransacao autorizar(Long idCupom, int sequencia, TipoTransacaoTef tipo, BigDecimal valor, int parcelas,
                                     Long idCaixa, Long idOperador) {
        if (idCupom == null || tipo == null || valor == null || valor.signum() <= 0) {
            throw new IllegalArgumentException("Cupom, tipo e valor positivo são obrigatórios para o TEF.");
        }
        ClienteTef cliente = provider.exigir();
        BigDecimal valorFinal = valor.setScale(2, java.math.RoundingMode.HALF_UP);
        int parcelasFinal = tipo == TipoTransacaoTef.CREDITO ? Math.max(1, parcelas) : 1;

        List<PdvTefTransacao> anteriores = repository.findByIdPdvVendaCabecalhoAndSequenciaOrderByTentativaDesc(idCupom, sequencia);
        int tentativa = 1;
        if (!anteriores.isEmpty()) {
            PdvTefTransacao ultima = anteriores.get(0);
            tentativa = ultima.getTentativa() + 1;
            if (ultima.getSituacao() == StatusTef.APROVADA && ultima.getTipo() == tipo
                    && ultima.getValor().compareTo(valorFinal) == 0 && ultima.getParcelas() == parcelasFinal) {
                LOGGER.info("Reentrada TEF: reaproveitando transação aprovada {}", ultima.getReferencia());
                return ultima;
            }
            if (ultima.getSituacao().pendente()) {
                PdvTefTransacao resolvida = resolverPendente(ultima);
                if (resolvida.getSituacao().pendente()) {
                    throw new TefException("Existe uma transação TEF anterior deste pagamento ainda pendente de resolução ("
                            + resolvida.getReferencia() + "). Aguarde a regularização antes de tentar de novo.");
                }
            }
        }

        PdvTefTransacao t = new PdvTefTransacao();
        t.setReferencia("T" + idCupom + "-" + sequencia + "-" + tentativa);
        t.setIdPdvVendaCabecalho(idCupom);
        t.setSequencia(sequencia);
        t.setTentativa(tentativa);
        t.setIdPdvCaixa(idCaixa);
        t.setIdPdvOperador(idOperador);
        t.setTipo(tipo);
        t.setValor(valorFinal);
        t.setParcelas(parcelasFinal);
        t.setDataCriacao(LocalDateTime.now());
        t.setDataAtualizacao(t.getDataCriacao());
        t = gravador.gravar(t); // ANTES de falar com o TEF

        RespostaTef resposta;
        try {
            resposta = cliente.efetuar(new ClienteTef.Solicitacao(t.getReferencia(), tipo, valorFinal, parcelasFinal, idCupom));
        } catch (RuntimeException ex) {
            LOGGER.error("Exceção inesperada no cliente TEF ({}): {}", t.getReferencia(), ex.getMessage(), ex);
            resposta = RespostaTef.erro("Falha inesperada no cliente TEF: " + ex.getMessage());
        }
        t.setCodigoRetorno(resposta.codigoRetorno());
        t.setMensagem(resposta.mensagem());

        if (resposta.aprovada() && (resposta.nsu() == null || resposta.nsu().isBlank())) {
            LOGGER.error("TEF devolveu aprovação sem NSU ({}): tratada como incerta.", t.getReferencia());
            resposta = RespostaTef.erro("Aprovação sem NSU — transação será desfeita");
            t.setMensagem(resposta.mensagem());
        }

        if (resposta.aprovada()) {
            t.setNsu(resposta.nsu());
            t.setNsuHost(resposta.nsuHost());
            t.setAutorizacao(resposta.autorizacao());
            t.setBandeira(resposta.bandeira());
            t.setRede(resposta.rede());
            t.setComprovanteLoja(resposta.comprovanteLoja());
            t.setComprovanteCliente(resposta.comprovanteCliente());
            t.transitar(StatusTef.APROVADA);
            return gravador.gravar(t);
        }
        if (resposta.resultado() == RespostaTef.Resultado.NEGADA) {
            t.transitar(StatusTef.NEGADA);
            return gravador.gravar(t);
        }
        t.transitar(StatusTef.INCERTA);
        t = gravador.gravar(t);
        return resolverPendente(t);
    }

    // ------------------------------------------------------------------ resolução

    /**
     * Resolve uma transação em estado de resultado desconhecido (INICIADA/INCERTA): consulta o host; se ele
     * aprovou, desfaz (NCN) — nenhuma venda foi gravada com ela; se não existe, marca NEGADA. Se o host estiver
     * inacessível, permanece INCERTA para nova tentativa.
     */
    public PdvTefTransacao resolverPendente(PdvTefTransacao t) {
        if (t.getSituacao() == StatusTef.APROVADA) {
            return t; // APROVADA exige decisão da venda (confirmar x desfazer): ver TefPendenciaService
        }
        if (!t.getSituacao().pendente()) {
            return t;
        }
        ClienteTef cliente = provider.exigir();
        if (t.getSituacao() == StatusTef.INICIADA) {
            t.transitar(StatusTef.INCERTA);
            t = gravador.gravar(t);
        }
        try {
            Optional<RespostaTef> noHost = cliente.consultar(t.getReferencia());
            if (noHost.isEmpty() || !noHost.get().aprovada()) {
                t.setMensagem(noHost.isEmpty() ? "Sem registro no host: transação não ocorreu" : noHost.get().mensagem());
                t.transitar(StatusTef.NEGADA);
                return gravador.gravar(t);
            }
            RespostaTef r = noHost.get();
            t.setNsu(r.nsu());
            t.setNsuHost(r.nsuHost());
            t.setAutorizacao(r.autorizacao());
            t.setBandeira(r.bandeira());
            t.setRede(r.rede());
            if (cliente.desfazer(referencia(t))) {
                t.setMensagem("Resultado incerto: host havia aprovado; transação desfeita (NCN)");
                t.transitar(StatusTef.DESFEITA);
            } else {
                t.setTentativasResolucao(t.getTentativasResolucao() + 1);
                t.setMensagem("Host aprovou mas o desfazimento (NCN) falhou; será retentado");
                t.tocar();
            }
            return gravador.gravar(t);
        } catch (ClienteTef.TefIndisponivelException ex) {
            t.setTentativasResolucao(t.getTentativasResolucao() + 1);
            t.setMensagem("Host indisponível para consulta; será retentado");
            t.tocar();
            return gravador.gravar(t);
        }
    }

    // ------------------------------------------------------------------ CNF / NCN

    /** CNF. Idempotente. Se o host não confirmar, permanece APROVADA (pendência) e devolve false. */
    public boolean confirmar(Long id) {
        PdvTefTransacao t = carregar(id);
        if (t.getSituacao() == StatusTef.CONFIRMADA || t.getSituacao() == StatusTef.CANCELADA) {
            return true;
        }
        if (t.getSituacao() != StatusTef.APROVADA) {
            throw new IllegalStateException("Só transação APROVADA pode ser confirmada. Situação: " + t.getSituacao());
        }
        boolean ok;
        try {
            ok = provider.exigir().confirmar(referencia(t));
        } catch (RuntimeException ex) {
            LOGGER.error("Exceção ao confirmar TEF {}: {}", t.getReferencia(), ex.getMessage());
            ok = false;
        }
        if (ok) {
            t.transitar(StatusTef.CONFIRMADA);
        } else {
            t.setTentativasResolucao(t.getTentativasResolucao() + 1);
            t.setMensagem("Confirmação (CNF) não concluída; será retentada");
            t.tocar();
        }
        gravador.gravar(t);
        return ok;
    }

    /** NCN. Idempotente. Só vale para transação ainda não confirmada. */
    public boolean desfazer(Long id) {
        PdvTefTransacao t = carregar(id);
        if (t.getSituacao() == StatusTef.DESFEITA || t.getSituacao() == StatusTef.NEGADA) {
            return true;
        }
        if (t.getSituacao() == StatusTef.INICIADA || t.getSituacao() == StatusTef.INCERTA) {
            StatusTef resultado = resolverPendente(t).getSituacao();
            return resultado == StatusTef.DESFEITA || resultado == StatusTef.NEGADA;
        }
        if (t.getSituacao() != StatusTef.APROVADA) {
            throw new IllegalStateException("Transação " + t.getSituacao() + " não pode ser desfeita (use cancelamento).");
        }
        boolean ok;
        try {
            ok = provider.exigir().desfazer(referencia(t));
        } catch (RuntimeException ex) {
            LOGGER.error("Exceção ao desfazer TEF {}: {}", t.getReferencia(), ex.getMessage());
            ok = false;
        }
        if (ok) {
            t.transitar(StatusTef.DESFEITA);
        } else {
            t.setTentativasResolucao(t.getTentativasResolucao() + 1);
            t.setMensagem("Desfazimento (NCN) não concluído; será retentado");
            t.tocar();
        }
        gravador.gravar(t);
        return ok;
    }

    // ------------------------------------------------------------------ CNC

    /**
     * Cancelamento (CNC) de uma transação confirmada. Idempotente (já CANCELADA devolve a mesma). Se a adquirente
     * recusar ou não responder, lança {@link TefException} e a transação continua CONFIRMADA.
     */
    public PdvTefTransacao cancelar(Long id, String motivo, Long idGerente) {
        PdvTefTransacao t = carregar(id);
        if (t.getSituacao() == StatusTef.CANCELADA) {
            return t;
        }
        if (t.getSituacao() == StatusTef.APROVADA) {
            if (!confirmar(id)) {
                throw new TefException("Transação ainda não confirmada no host; tente o cancelamento novamente em instantes.");
            }
            t = carregar(id);
        }
        if (t.getSituacao() != StatusTef.CONFIRMADA) {
            throw new TefException("Transação TEF " + t.getReferencia() + " está " + t.getSituacao() + " e não pode ser cancelada.");
        }
        RespostaTef r;
        try {
            r = provider.exigir().cancelar(referencia(t));
        } catch (RuntimeException ex) {
            r = RespostaTef.erro(ex.getMessage());
        }
        if (!r.aprovada()) {
            t.setMensagem("Cancelamento TEF não aprovado: " + r.mensagem());
            t.tocar();
            gravador.gravar(t);
            throw new TefException(r.incerta()
                    ? "O TEF não respondeu ao cancelamento; o estorno NÃO foi confirmado. Tente novamente."
                    : "Cancelamento recusado pelo TEF: " + r.mensagem());
        }
        t.setNsuCancelamento(r.nsu());
        t.setComprovanteCancelamento(r.comprovanteLoja() != null ? r.comprovanteLoja() : r.comprovanteCliente());
        t.setMotivoCancelamento(motivo);
        t.setIdGerenteCancelamento(idGerente);
        t.setMensagem(r.mensagem());
        t.transitar(StatusTef.CANCELADA);
        return gravador.gravar(t);
    }

    /**
     * Cancela no TEF todas as transações da venda (usado pelo cancelamento de venda). Idempotente: refazer depois
     * de uma falha parcial só cancela o que falta.
     */
    public List<PdvTefTransacao> cancelarDaVenda(Long idCupom, String motivo, Long idGerente) {
        List<PdvTefTransacao> todas = repository.findByIdPdvVendaCabecalhoOrderBySequenciaAscTentativaAsc(idCupom);
        List<PdvTefTransacao> canceladas = new java.util.ArrayList<>();
        for (PdvTefTransacao t : todas) {
            if (t.getSituacao() == StatusTef.CONFIRMADA || t.getSituacao() == StatusTef.APROVADA) {
                canceladas.add(cancelar(t.getId(), motivo, idGerente));
            } else if (t.getSituacao() == StatusTef.CANCELADA) {
                canceladas.add(t);
            }
        }
        return canceladas;
    }

    public boolean temTefAtivo(Long idCupom) {
        return repository.findByIdPdvVendaCabecalhoOrderBySequenciaAscTentativaAsc(idCupom).stream()
                .anyMatch(t -> t.getSituacao() == StatusTef.CONFIRMADA || t.getSituacao() == StatusTef.APROVADA);
    }

    // ------------------------------------------------------------------ util

    private PdvTefTransacao carregar(Long id) {
        return repository.findById(id).orElseThrow(() -> new IllegalArgumentException("Transação TEF #" + id + " não encontrada."));
    }

    static ClienteTef.Referencia referencia(PdvTefTransacao t) {
        return new ClienteTef.Referencia(t.getReferencia(), t.getNsu(), t.getNsuHost(), t.getValor());
    }
}
