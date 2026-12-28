package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.security.EscopoEmpresa;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.dto.ValidadeCertificadoResponse;
import br.com.cactusdigital.erp.fiscal.dto.ValidadeCertificadoResponse.Situacao;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import br.com.cactusdigital.erp.fiscal.sefaz.CertificadoDigitalProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

@Service
@RequiredArgsConstructor
public class ValidadeCertificadoService {

    static final int DIAS_ALERTA = 30;
    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    private final CadastroClient cadastroClient;
    private final CertificadoDigitalProvider certificadoProvider;

    public ValidadeCertificadoResponse consultar(Long empresaId) {
        EscopoEmpresa.exigir(empresaId);
        var configuracao = cadastroClient.buscarConfiguracaoFiscal(empresaId);
        try {
            return certificadoProvider.validadeA1(configuracao)
                    .map(ValidadeCertificadoService::avaliar)
                    .orElseGet(() -> semData(Situacao.A3_NAO_VERIFICADO));
        } catch (BusinessException ex) {
            // A mensagem original cita alias e caminho do arquivo: a tela recebe só a situação.
            return semData(ex.getErrorCode() == FiscalErrorCode.CERTIFICADO_NAO_CONFIGURADO
                    ? Situacao.NAO_CONFIGURADO : Situacao.ILEGIVEL);
        }
    }

    private static ValidadeCertificadoResponse avaliar(Instant validoAte) {
        LocalDate data = validoAte.atZone(FUSO).toLocalDate();
        long dias = ChronoUnit.DAYS.between(LocalDate.now(FUSO), data);
        Situacao situacao = validoAte.isBefore(Instant.now()) ? Situacao.VENCIDO
                : dias <= DIAS_ALERTA ? Situacao.VENCE_EM_BREVE : Situacao.VALIDO;
        return new ValidadeCertificadoResponse(situacao, data, dias);
    }

    private static ValidadeCertificadoResponse semData(Situacao situacao) {
        return new ValidadeCertificadoResponse(situacao, null, null);
    }
}
