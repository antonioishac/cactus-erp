package br.com.cactuserp.pdv.service;

import br.com.cactuserp.pdv.entity.PdvCaixa;
import br.com.cactuserp.pdv.entity.PdvMovimento;
import br.com.cactuserp.pdv.entity.PdvOperador;
import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.StatusVenda;
import br.com.cactuserp.pdv.repository.PdvVendaCabecalhoRepository;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 2ª via de cupom/recibo de venda comum. Regras: a última venda finalizada do movimento do próprio operador sai
 * sem autorização extra; uma venda qualquer por número exige gerente/supervisor. Toda 2ª via impressa gera uma linha
 * em {@code PDV_REIMPRESSAO} (quem pediu, quem autorizou, qual venda, qual via) e o papel sai marcado "2A VIA".
 */
@Service
public class ReimpressaoCupomService {

    public static final String ORIGEM_ULTIMA = "ULTIMA";
    public static final String ORIGEM_NUMERO = "NUMERO";

    private final PdvVendaCabecalhoRepository vendaRepository;
    private final ImpressaoService impressaoService;
    private final JdbcTemplate jdbc;

    public ReimpressaoCupomService(PdvVendaCabecalhoRepository vendaRepository, ImpressaoService impressaoService,
                                   JdbcTemplate jdbc) {
        this.vendaRepository = vendaRepository;
        this.impressaoService = impressaoService;
        this.jdbc = jdbc;
    }

    /** @return a venda impressa (número = id). */
    public PdvVendaCabecalho reimprimirUltima(PdvCaixa caixa, PdvMovimento movimento, PdvOperador solicitante) {
        if (solicitante == null || movimento == null) {
            throw new IllegalArgumentException("Operador e movimento são obrigatórios para reimprimir.");
        }
        List<PdvVendaCabecalho> fechadas =
                vendaRepository.findByPdvMovimentoAndStatusVendaOrderByIdAsc(movimento, StatusVenda.F);
        if (fechadas.isEmpty()) {
            throw new IllegalStateException("Não há venda finalizada neste movimento para reimprimir.");
        }
        return imprimirERegistrar(caixa, fechadas.get(fechadas.size() - 1), solicitante, null, ORIGEM_ULTIMA);
    }

    /** Venda por número: exige autorizador com alçada de gerente/supervisor. */
    public PdvVendaCabecalho reimprimirPorNumero(PdvCaixa caixa, long numeroVenda, PdvOperador solicitante,
                                                 PdvOperador autorizador) {
        if (solicitante == null) {
            throw new IllegalArgumentException("Operador é obrigatório para reimprimir.");
        }
        if (autorizador == null || autorizador.getColaborador() == null
                || autorizador.getColaborador().getNivelAutorizacao() == null
                || !autorizador.getColaborador().getNivelAutorizacao().podeAutorizarMovimento()) {
            throw new SecurityException("Reimprimir venda por número exige autorização de gerente ou supervisor.");
        }
        PdvVendaCabecalho venda = vendaRepository.findById(numeroVenda)
                .orElseThrow(() -> new IllegalArgumentException("Venda " + numeroVenda + " não encontrada."));
        return imprimirERegistrar(caixa, venda, solicitante, autorizador, ORIGEM_NUMERO);
    }

    private PdvVendaCabecalho imprimirERegistrar(PdvCaixa caixa, PdvVendaCabecalho venda, PdvOperador solicitante,
                                                 PdvOperador autorizador, String origem) {
        if (venda.getStatusVenda() != StatusVenda.F) {
            throw new IllegalStateException("Só vendas finalizadas podem ser reimpressas (venda "
                    + venda.getId() + " está " + venda.getStatusVenda() + ").");
        }
        if (!impressaoService.imprimirSegundaVia(caixa, venda)) {
            throw new IllegalStateException("Impressora não configurada ou indisponível — nada foi impresso.");
        }
        int via = 1 + jdbc.queryForObject(
                "SELECT COUNT(*) FROM PDV_REIMPRESSAO WHERE ID_PDV_VENDA_CABECALHO = ?", Integer.class, venda.getId());
        jdbc.update("INSERT INTO PDV_REIMPRESSAO (DATA_HORA, ID_PDV_VENDA_CABECALHO, ID_PDV_MOVIMENTO, ID_OPERADOR, "
                        + "ID_AUTORIZADOR, ORIGEM, VIA) VALUES (?,?,?,?,?,?,?)",
                Timestamp.valueOf(LocalDateTime.now()), venda.getId(),
                venda.getPdvMovimento() != null ? venda.getPdvMovimento().getId() : null,
                solicitante.getId(), autorizador != null ? autorizador.getId() : null, origem, via);
        return venda;
    }
}
