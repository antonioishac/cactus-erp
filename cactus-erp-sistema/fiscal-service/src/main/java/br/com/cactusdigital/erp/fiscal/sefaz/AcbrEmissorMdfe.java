package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.fiscal.AcbrMonitorClient;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.entity.MdfeCabecalho;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import br.com.cactusdigital.erp.fiscal.service.MdfeIniBuilder;
import java.io.IOException;
import java.time.Instant;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Fallback do MDF-e via ACBr Monitor ({@code cactus.fiscal.mdfe.provedor=acbr}). Comportamento herdado do
 * {@code MdfeCabecalhoService} original: o layout do {@code MDFe.INI} nunca foi confirmado contra um ACBr real (ver
 * {@link MdfeIniBuilder}) e o certificado efetivo é o do ACBrMonitor.ini, por isso a trava usa
 * {@link TravaSomenteHomologacao#verificarViaAcbr}.
 */
@Component
@ConditionalOnProperty(name = "cactus.fiscal.mdfe.provedor", havingValue = "acbr")
class AcbrEmissorMdfe implements EmissorMdfe {

    private final AcbrMonitorClient acbr;
    private final MdfeIniBuilder iniBuilder;
    private final TravaSomenteHomologacao trava;
    private final String host;
    private final int porta;

    AcbrEmissorMdfe(AcbrMonitorClient acbr, MdfeIniBuilder iniBuilder, TravaSomenteHomologacao trava,
                    @Value("${cactus.acbr.host}") String host, @Value("${cactus.acbr.porta}") int porta) {
        this.acbr = acbr;
        this.iniBuilder = iniBuilder;
        this.trava = trava;
        this.host = host;
        this.porta = porta;
    }

    @Override
    public RetornoMdfe autorizar(MdfeCabecalho mdfe, EmpresaFiscalDTO emitente, EmpresaConfiguracaoFiscalDTO configuracao) {
        trava.verificarViaAcbr(configuracao, mdfe.getAmbiente());
        if (MdfeCabecalho.CARGA_PROPRIA.equals(mdfe.getTipoEmitente())) {
            throw new BusinessException(FiscalErrorCode.DOCUMENTO_FISCAL_INVALIDO,
                    "MDF-e de carga própria só é emitido direto na SEFAZ (cactus.fiscal.mdfe.provedor=sefaz)");
        }
        String resposta;
        try {
            resposta = acbr.enviarComando(host, porta, iniBuilder.construirComando(mdfe, emitente, 1));
        } catch (IOException ex) {
            throw new FalhaComunicacaoSefazException(null, ex);
        }
        if (acbr.respostaComErro(resposta)) {
            return new RetornoMdfe(RetornoMdfe.Resultado.REJEITADO, null, null, null, truncar(resposta, 500));
        }
        return new RetornoMdfe(RetornoMdfe.Resultado.AUTORIZADO, extrair(resposta, "ChMDFe", 44),
                extrair(resposta, "NProt", 30), "100", "Autorizado.");
    }

    @Override
    public RetornoEventoSefaz encerrar(MdfeCabecalho mdfe, EmpresaFiscalDTO emitente, EmpresaConfiguracaoFiscalDTO configuracao) {
        trava.verificarViaAcbr(configuracao, mdfe.getAmbiente());
        return evento(iniBuilder.construirComandoEncerramento(mdfe, emitente.cnpj()));
    }

    @Override
    public RetornoEventoSefaz cancelar(MdfeCabecalho mdfe, EmpresaFiscalDTO emitente, EmpresaConfiguracaoFiscalDTO configuracao) {
        trava.verificarViaAcbr(configuracao, mdfe.getAmbiente());
        return evento(iniBuilder.construirComandoCancelamento(mdfe, emitente.cnpj()));
    }

    /** Evento só vale com {@code CStat=135}: o {@code OK:} do ACBr diz que a comunicação funcionou, não que a SEFAZ aceitou. */
    private RetornoEventoSefaz evento(String comando) {
        String resposta;
        try {
            resposta = acbr.enviarComando(host, porta, comando);
        } catch (IOException ex) {
            throw new BusinessException(FiscalErrorCode.FALHA_COMUNICACAO_ACBR, "Falha de comunicação com o ACBr Monitor: " + ex.getMessage());
        }
        String status = extrair(resposta, "CStat", 3);
        String motivo = extrair(resposta, "XMotivo", 400);
        boolean ok = !acbr.respostaComErro(resposta) && "135".equals(status);
        return new RetornoEventoSefaz(ok, status, ok ? motivo : (motivo != null ? motivo : "Resposta do ACBr: " + truncar(resposta, 400)),
                extrair(resposta, "NProt", 30), ok ? Instant.now() : null, null);
    }

    private static String truncar(String texto, int max) {
        return texto == null || texto.length() <= max ? texto : texto.substring(0, max);
    }

    private static String extrair(String texto, String chave, int max) {
        if (texto == null) {
            return null;
        }
        var matcher = Pattern.compile("(?im)^\\s*" + chave + "\\s*=\\s*(.+?)\\s*$").matcher(texto);
        return matcher.find() ? truncar(matcher.group(1), max) : null;
    }
}
