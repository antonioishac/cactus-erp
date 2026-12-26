package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.common.fiscal.AcbrMonitorClient;
import br.com.cactusdigital.erp.fiscal.client.dto.ClienteFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.entity.CteCabecalho;
import br.com.cactusdigital.erp.fiscal.service.CteIniBuilder;
import java.io.IOException;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Fallback do CT-e via ACBr Monitor ({@code cactus.fiscal.cte.provedor=acbr}). Comportamento herdado do
 * {@code CteCabecalhoService} original; o layout do {@code CTe.INI} nunca foi confirmado (ver {@link CteIniBuilder}) e
 * o certificado efetivo é o do ACBrMonitor.ini, por isso a trava usa {@link TravaSomenteHomologacao#verificarViaAcbr}.
 */
@Component
@ConditionalOnProperty(name = "cactus.fiscal.cte.provedor", havingValue = "acbr")
class AcbrEmissorCte implements EmissorCte {

    private final AcbrMonitorClient acbr;
    private final CteIniBuilder iniBuilder;
    private final TravaSomenteHomologacao trava;
    private final String host;
    private final int porta;

    AcbrEmissorCte(AcbrMonitorClient acbr, CteIniBuilder iniBuilder, TravaSomenteHomologacao trava,
                   @Value("${cactus.acbr.host}") String host, @Value("${cactus.acbr.porta}") int porta) {
        this.acbr = acbr;
        this.iniBuilder = iniBuilder;
        this.trava = trava;
        this.host = host;
        this.porta = porta;
    }

    @Override
    public RetornoCte autorizar(CteCabecalho cte, EmpresaFiscalDTO emitente, ClienteFiscalDTO destinatario,
                                ClienteFiscalDTO transportadora, EmpresaConfiguracaoFiscalDTO configuracao, ParticipantesCte participantes) {
        trava.verificarViaAcbr(configuracao, cte.getAmbiente());
        if (cte.getExpedidorClienteId() != null || cte.getRecebedorClienteId() != null || cte.getTomadorClienteId() != null
                || cte.getFaturaNumero() != null) {
            throw new br.com.cactusdigital.erp.common.exception.BusinessException(
                    br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode.DOCUMENTO_FISCAL_INVALIDO,
                    "Expedidor, recebedor, tomador 'outros' e cobrança só com cactus.fiscal.cte.provedor=sefaz");
        }
        String resposta;
        try {
            resposta = acbr.enviarComando(host, porta, iniBuilder.construirComando(cte, emitente, destinatario, transportadora, 1));
        } catch (IOException ex) {
            throw new FalhaComunicacaoSefazException(null, ex);
        }
        if (acbr.respostaComErro(resposta)) {
            return new RetornoCte(RetornoCte.Resultado.REJEITADO, null, null, null, truncar(resposta, 500));
        }
        return new RetornoCte(RetornoCte.Resultado.AUTORIZADO, extrair(resposta, "ChCTe", 44),
                extrair(resposta, "NProt", 30), "100", "Autorizado.");
    }

    @Override
    public RetornoEventoSefaz cancelar(CteCabecalho cte, EmpresaFiscalDTO emitente, EmpresaConfiguracaoFiscalDTO configuracao) {
        throw new br.com.cactusdigital.erp.common.exception.BusinessException(
                br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode.CANCELAMENTO_CTE_INDISPONIVEL_NO_PROVEDOR);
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
