package br.com.cactuserp.pdv.service.tef;

import br.com.cactuserp.pdv.entity.PdvCaixa;
import br.com.cactuserp.pdv.entity.PdvTefTransacao;
import br.com.cactuserp.pdv.entity.StatusTef;
import br.com.cactuserp.pdv.repository.PdvTefTransacaoRepository;
import br.com.cactuserp.pdv.service.EscPosBuilder;
import br.com.cactuserp.pdv.service.ImpressaoService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Optional;
import java.util.List;

/**
 * Comprovantes TEF: via do estabelecimento e via do cliente (texto devolvido pelo TEF, impresso como veio — a
 * adquirente exige o conteúdo íntegro), reimpressão e comprovante de cancelamento.
 */
@Service
public class TefComprovanteService {

    private static final Logger LOGGER = LoggerFactory.getLogger(TefComprovanteService.class);

    private final PdvTefTransacaoRepository repository;
    private final ImpressaoService impressaoService;

    @Value("${cactus.pdv.tef.imprimir-via-cliente:true}")
    private boolean imprimirViaCliente = true;

    public TefComprovanteService(PdvTefTransacaoRepository repository, ImpressaoService impressaoService) {
        this.repository = repository;
        this.impressaoService = impressaoService;
    }

    /** Imprime os comprovantes de uma venda (após o CNF). Nunca lança: falha de impressora não desfaz a venda. */
    public void imprimirDaVenda(PdvCaixa caixa, Long idCupom) {
        try {
            List<String> vias = montarVias(repository.findByIdPdvVendaCabecalhoOrderBySequenciaAscTentativaAsc(idCupom), false);
            enviar(caixa, vias);
        } catch (Exception ex) {
            LOGGER.error("Falha ao imprimir comprovantes TEF do cupom #{}", idCupom, ex);
        }
    }

    /** Reimpressão (marcada como tal). */
    public int reimprimir(PdvCaixa caixa, Long idCupom) {
        List<String> vias = montarVias(repository.findByIdPdvVendaCabecalhoOrderBySequenciaAscTentativaAsc(idCupom), true);
        enviar(caixa, vias);
        return vias.size();
    }

    private static final EnumSet<StatusTef> COM_COMPROVANTE = EnumSet.of(StatusTef.APROVADA, StatusTef.CONFIRMADA, StatusTef.CANCELADA);

    /** Reimprime a última transação do caixa que tem comprovante. Devolve quantas vias foram enviadas (0 = nada a reimprimir). */
    public int reimprimirUltimo(PdvCaixa caixa) {
        Optional<PdvTefTransacao> ultima = repository.findFirstByIdPdvCaixaAndSituacaoInOrderByIdDesc(caixa.getId(), COM_COMPROVANTE);
        if (ultima.isEmpty()) {
            return 0;
        }
        List<String> vias = montarVias(List.of(ultima.get()), true);
        enviar(caixa, vias);
        return vias.size();
    }

    /** Reimprime uma transação específica (lista do dia). */
    public int reimprimirTransacao(PdvCaixa caixa, Long idTransacao) {
        PdvTefTransacao t = repository.findById(idTransacao)
                .orElseThrow(() -> new IllegalArgumentException("Transação TEF #" + idTransacao + " não encontrada."));
        List<String> vias = montarVias(List.of(t), true);
        enviar(caixa, vias);
        return vias.size();
    }

    /** Transações TEF do caixa no dia (todas as situações, mais recente primeiro). */
    public List<PdvTefTransacao> transacoesDoDia(PdvCaixa caixa, LocalDate dia) {
        return repository.findByIdPdvCaixaAndDataCriacaoBetweenOrderByIdDesc(caixa.getId(), dia.atStartOfDay(), dia.plusDays(1).atStartOfDay());
    }

    /** Há comprovante para reimprimir nesta transação? */
    public static boolean temComprovante(PdvTefTransacao t) {
        return COM_COMPROVANTE.contains(t.getSituacao())
                && (t.getComprovanteLoja() != null || t.getComprovanteCliente() != null || t.getComprovanteCancelamento() != null);
    }

    private void enviar(PdvCaixa caixa, List<String> vias) {
        for (String via : vias) {
            EscPosBuilder b = new EscPosBuilder().inicializar();
            for (String linha : via.split("\n")) {
                b.linha(linha);
            }
            b.cortarPapel();
            impressaoService.imprimirBytes(caixa, b.build());
        }
    }

    /**
     * Monta o texto de cada via a imprimir: loja + cliente por transação aprovada/confirmada e, para as
     * canceladas, o comprovante de cancelamento. Transações negadas/desfeitas não geram comprovante.
     */
    public List<String> montarVias(List<PdvTefTransacao> transacoes, boolean reimpressao) {
        List<String> vias = new ArrayList<>();
        String marca = reimpressao ? "*** REIMPRESSAO ***\n" : "";
        for (PdvTefTransacao t : transacoes) {
            if (t.getSituacao() == StatusTef.APROVADA || t.getSituacao() == StatusTef.CONFIRMADA || t.getSituacao() == StatusTef.CANCELADA) {
                if (t.getComprovanteLoja() != null) {
                    vias.add(marca + t.getComprovanteLoja());
                }
                if (imprimirViaCliente && t.getComprovanteCliente() != null) {
                    vias.add(marca + t.getComprovanteCliente());
                }
            }
            if (t.getSituacao() == StatusTef.CANCELADA && t.getComprovanteCancelamento() != null) {
                vias.add(marca + t.getComprovanteCancelamento());
            }
        }
        return vias;
    }
}
