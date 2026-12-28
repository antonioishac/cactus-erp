package br.com.cactusdigital.erp.contabilidade.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ErroComumCode;
import br.com.cactusdigital.erp.common.security.EscopoEmpresa;
import br.com.cactusdigital.erp.contabilidade.entity.LancamentoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.PartidaContabil;
import br.com.cactusdigital.erp.contabilidade.entity.TipoPartida;
import br.com.cactusdigital.erp.contabilidade.repository.LancamentoContabilRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.stream.Collectors;

/** Livro Diário do período em CSV (uma linha por partida) para importar no sistema do contador. */
@Service
@RequiredArgsConstructor
public class ExportacaoLancamentosService {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String CABECALHO = "lancamento;data;tipo;conta;conta_referencial;nome_conta;centro_custo;valor;"
            + "historico;complemento;documento;situacao;estorno_de";

    private final LancamentoContabilRepository repository;

    @Transactional(readOnly = true)
    public byte[] gerarCsv(Long empresaId, LocalDate dataInicio, LocalDate dataFim) {
        EscopoEmpresa.exigir(empresaId);
        if (dataFim.isBefore(dataInicio) || ChronoUnit.DAYS.between(dataInicio, dataFim) >= 366) {
            throw new BusinessException(ErroComumCode.REQUISICAO_INVALIDA, "Informe um período de até um ano");
        }
        var csv = new StringBuilder("\uFEFF").append(CABECALHO).append("\r\n");
        for (LancamentoContabil l : repository.buscarLancadosNoPeriodoComPartidas(empresaId, dataInicio, dataFim)) {
            for (PartidaContabil p : l.getPartidas()) {
                csv.append(linha(
                        String.valueOf(l.getId()),
                        l.getDataLancamento().format(DATA),
                        p.getTipoPartida() == TipoPartida.DEBITO ? "D" : "C",
                        p.getConta().getCodigo(),
                        p.getConta().getCodigoReferencialRfb(),
                        p.getConta().getNome(),
                        p.getCentroCusto() == null ? null : p.getCentroCusto().getCodigo(),
                        p.getValor().setScale(2, java.math.RoundingMode.HALF_UP).toPlainString().replace('.', ','),
                        l.getHistorico(),
                        p.getHistoricoComplementar(),
                        l.getNumeroDocumento(),
                        l.getSituacao().name(),
                        l.getEstornoDeId() == null ? null : l.getEstornoDeId().toString()));
            }
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String linha(String... celulas) {
        return Arrays.stream(celulas).map(ExportacaoLancamentosService::celula).collect(Collectors.joining(";")) + "\r\n";
    }

    /** Neutraliza fórmula de planilha e protege separador, aspas e quebra de linha. */
    private static String celula(String valor) {
        if (valor == null || valor.isEmpty()) {
            return "";
        }
        String t = "=+-@\t\r".indexOf(valor.charAt(0)) >= 0 ? "'" + valor : valor;
        return t.matches("(?s).*[;\"\r\n].*") ? "\"" + t.replace("\"", "\"\"") + "\"" : t;
    }
}
