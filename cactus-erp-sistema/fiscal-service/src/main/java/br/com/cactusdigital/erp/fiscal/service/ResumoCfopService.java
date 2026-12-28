package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ErroComumCode;
import br.com.cactusdigital.erp.common.report.ColunaRelatorio;
import br.com.cactusdigital.erp.common.report.ConsultaRelatorio;
import br.com.cactusdigital.erp.common.report.MotorRelatorio;
import br.com.cactusdigital.erp.common.report.ResultadoRelatorio;
import br.com.cactusdigital.erp.common.security.EscopoEmpresa;
import br.com.cactusdigital.erp.fiscal.dto.ResumoCfopItem;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalConsumidorRepository;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalEletronicaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/** Conferência do contador: NF-e e NFC-e autorizadas do período por CFOP e CST. */
@Service
@RequiredArgsConstructor
public class ResumoCfopService {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final List<ColunaRelatorio> COLUNAS = List.of(
            ColunaRelatorio.texto("modelo", "Modelo"),
            ColunaRelatorio.texto("cfop", "CFOP"),
            ColunaRelatorio.texto("cst", "CST/CSOSN"),
            ColunaRelatorio.moeda("produtos", "Produtos", true),
            ColunaRelatorio.moeda("desconto", "Desconto", true),
            ColunaRelatorio.moeda("baseIcms", "Base ICMS", true),
            ColunaRelatorio.moeda("icms", "ICMS", true),
            ColunaRelatorio.moeda("st", "ICMS ST", true),
            ColunaRelatorio.moeda("ipi", "IPI", true),
            ColunaRelatorio.moeda("ibs", "IBS", true),
            ColunaRelatorio.moeda("cbs", "CBS", true));

    private final NotaFiscalEletronicaRepository nfeRepository;
    private final NotaFiscalConsumidorRepository nfceRepository;

    @Transactional(readOnly = true)
    public List<ResumoCfopItem> resumir(Long empresaId, LocalDate dataInicio, LocalDate dataFim) {
        EscopoEmpresa.exigir(empresaId);
        if (dataFim.isBefore(dataInicio) || ChronoUnit.DAYS.between(dataInicio, dataFim) >= PacoteContadorService.MAXIMO_DIAS) {
            throw new BusinessException(ErroComumCode.REQUISICAO_INVALIDA, "Informe um período de até um ano");
        }
        Instant inicio = dataInicio.atStartOfDay(FUSO).toInstant();
        Instant fim = dataFim.plusDays(1).atStartOfDay(FUSO).toInstant();
        var itens = new ArrayList<>(nfeRepository.resumirPorCfop(empresaId, inicio, fim));
        itens.addAll(nfceRepository.resumirPorCst(empresaId, inicio, fim));
        return itens;
    }

    public ResultadoRelatorio paraRelatorio(List<ResumoCfopItem> itens) {
        return MotorRelatorio.executar(COLUNAS, itens, new ConsultaRelatorio(null, null, null, null), true);
    }
}
