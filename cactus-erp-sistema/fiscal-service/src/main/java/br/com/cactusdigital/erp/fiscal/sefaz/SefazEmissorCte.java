package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.dto.ClienteFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.entity.CteCabecalho;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import com.fincatto.documentofiscal.DFConfig;
import com.fincatto.documentofiscal.cte.CTeConfig;
import com.fincatto.documentofiscal.cte400.classes.evento.CTeEventoRetorno;
import com.fincatto.documentofiscal.cte400.classes.evento.CTeInfoEventoRetorno;
import com.fincatto.documentofiscal.cte400.classes.envio.CTeEnvioRetorno;
import com.fincatto.documentofiscal.cte400.classes.envio.CTeProtocoloInfo;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNota;
import com.fincatto.documentofiscal.cte400.classes.nota.consulta.CTeNotaConsultaRetorno;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoSuplementares;
import com.fincatto.documentofiscal.cte400.utils.CTeGeraQRCode;
import com.fincatto.documentofiscal.cte400.webservices.WSFacade;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.xml.sax.SAXException;

/**
 * CT-e direto no autorizador da SEFAZ, pela biblioteca {@code com.github.wmixvideo:nfe} (pacote {@code cte400}; sem
 * ACBr Monitor). Provedor padrão; o ACBr é o fallback ({@code cactus.fiscal.cte.provedor=acbr}).
 *
 * <p>Recepção síncrona: a biblioteca assina, valida no XSD <b>antes</b> de qualquer rede (erro vira 422, nada é
 * enviado) e transmite. Duplicidade (cStat 204) é reconciliada por consulta à chave. A trava somente-homologação é
 * aplicada por {@link NfeConfigFactory} antes de abrir certificado ou montar o cliente SEFAZ.</p>
 */
@Component
@ConditionalOnProperty(name = "cactus.fiscal.cte.provedor", havingValue = "sefaz", matchIfMissing = true)
class SefazEmissorCte implements EmissorCte {

    private static final Logger log = LoggerFactory.getLogger(SefazEmissorCte.class);
    private static final String AUTORIZADO = "100";
    private static final String DUPLICIDADE = "204";
    /** O reenvio de um documento em ERRO pode estourar o prazo da data de emissão tendo sido autorizado antes. */
    private static final String EMISSAO_ATRASADA = "228";
    private static final String EVENTO_REGISTRADO = "135";

    private final NfeConfigFactory configFactory;
    private final CteDocumentoBuilder documentoBuilder;

    SefazEmissorCte(NfeConfigFactory configFactory, CteDocumentoBuilder documentoBuilder) {
        this.configFactory = configFactory;
        this.documentoBuilder = documentoBuilder;
    }

    @Override
    public RetornoCte autorizar(CteCabecalho cte, EmpresaFiscalDTO emitente, ClienteFiscalDTO destinatario,
                                ClienteFiscalDTO transportadora, EmpresaConfiguracaoFiscalDTO configuracao, ParticipantesCte participantes) {
        CTeConfig config = configFactory.criarCte(cte.getAmbiente(), emitente, configuracao);
        CTeNota documento = montar(cte, emitente, destinatario, transportadora, participantes);
        String chave = documento.getCteNotaInfo().getChaveAcesso();
        qrCode(documento, config);

        WSFacade facade;
        try {
            facade = criarFacade(config);
        } catch (Exception ex) {
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_INVALIDO, "Não foi possível preparar a conexão com a SEFAZ: " + ex.getMessage());
        }
        try (facade) {
            CTeEnvioRetorno retorno = facade.enviaCTe(documento).getRetorno();
            CTeProtocoloInfo protocolo = retorno.getProtocolo() != null ? retorno.getProtocolo().getInfo() : null;
            String status = protocolo != null ? protocolo.getStatus() : retorno.getStatus();
            String motivo = protocolo != null ? protocolo.getMotivo() : retorno.getMotivo();
            if (DUPLICIDADE.equals(status) || EMISSAO_ATRASADA.equals(status)) {
                return reconciliarDuplicidade(facade, chave, status, motivo);
            }
            if (AUTORIZADO.equals(status) && protocolo != null) {
                return new RetornoCte(RetornoCte.Resultado.AUTORIZADO, chave, protocolo.getNumeroProtocolo(), status, motivo);
            }
            return new RetornoCte(RetornoCte.Resultado.REJEITADO, chave, null, status, motivo);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            throw new BusinessException(FiscalErrorCode.DOCUMENTO_FISCAL_INVALIDO, ex.getMessage());
        } catch (SAXException ex) {
            throw new BusinessException(FiscalErrorCode.DOCUMENTO_FISCAL_INVALIDO, "XSD: " + ex.getMessage());
        } catch (Exception ex) {
            log.warn("CT-e {}: SEFAZ sem resposta utilizável", chave, ex);
            throw new FalhaComunicacaoSefazException(chave, ex);
        }
    }

    @Override
    public RetornoEventoSefaz cancelar(CteCabecalho cte, EmpresaFiscalDTO emitente, EmpresaConfiguracaoFiscalDTO configuracao) {
        CTeConfig config = configFactory.criarCte(cte.getAmbiente(), emitente, configuracao);
        WSFacade facade;
        try {
            facade = criarFacade(config);
        } catch (Exception ex) {
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_INVALIDO, "Não foi possível preparar a conexão com a SEFAZ: " + ex.getMessage());
        }
        try (facade) {
            return interpretar(facade.cancelaNota(cte.getChaveAcesso(), cte.getProtocoloAutorizacao(), cte.getJustificativaCancelamento()));
        } catch (IllegalArgumentException | IllegalStateException ex) {
            throw new BusinessException(FiscalErrorCode.DOCUMENTO_FISCAL_INVALIDO, ex.getMessage());
        } catch (SAXException ex) {
            throw new BusinessException(FiscalErrorCode.DOCUMENTO_FISCAL_INVALIDO, "XSD: " + ex.getMessage());
        } catch (Exception ex) {
            log.warn("CT-e {}: SEFAZ sem resposta utilizável no cancelamento", cte.getChaveAcesso(), ex);
            throw new FalhaComunicacaoSefazException(cte.getChaveAcesso(), ex);
        }
    }

    static RetornoEventoSefaz interpretar(CTeEventoRetorno retorno) {
        CTeInfoEventoRetorno info = retorno == null ? null : retorno.getInfoEventoRetorno();
        if (info == null) {
            return new RetornoEventoSefaz(false, null, "Resposta da SEFAZ sem retorno do evento", null, null, null);
        }
        String status = String.valueOf(info.getCodigoStatus());
        boolean registrado = EVENTO_REGISTRADO.equals(status);
        Instant registro = info.getDataHoraRegistro() != null
                ? info.getDataHoraRegistro().atZone(DFConfig.getTimezoneSP().toZoneId()).toInstant()
                : (registrado ? Instant.now() : null);
        return new RetornoEventoSefaz(registrado, status, info.getMotivo(), info.getNumeroProtocolo(), registro, null);
    }

    private RetornoCte reconciliarDuplicidade(WSFacade facade, String chave, String status, String motivo) throws Exception {
        CTeNotaConsultaRetorno consulta = facade.consultaNota(chave);
        CTeProtocoloInfo protocolo = consulta.getProtocolo() != null ? consulta.getProtocolo().getInfo() : null;
        if (protocolo != null && AUTORIZADO.equals(protocolo.getStatus())) {
            log.info("CT-e {}: duplicidade reconciliada pela consulta (cStat {})", chave, protocolo.getStatus());
            return new RetornoCte(RetornoCte.Resultado.AUTORIZADO, chave, protocolo.getNumeroProtocolo(), protocolo.getStatus(), protocolo.getMotivo());
        }
        return new RetornoCte(RetornoCte.Resultado.REJEITADO, chave, null, status,
                motivo + " | consulta: " + consulta.getStatus() + " " + consulta.getMotivo());
    }

    private CTeNota montar(CteCabecalho cte, EmpresaFiscalDTO emitente, ClienteFiscalDTO destinatario, ClienteFiscalDTO transportadora,
                           ParticipantesCte participantes) {
        try {
            return documentoBuilder.construir(cte, emitente, destinatario, transportadora, participantes);
        } catch (BusinessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            // Os setters da biblioteca validam tamanho/formato de cada campo do leiaute.
            throw new BusinessException(FiscalErrorCode.DOCUMENTO_FISCAL_INVALIDO, String.valueOf(ex.getMessage()));
        }
    }

    /** {@code infCTeSupl/qrCodCTe} (rejeições 850-852): URL da UF da chave; em contingência a biblioteca assina a chave. */
    static void qrCode(CTeNota documento, CTeConfig config) {
        try {
            documento.setInfoSuplementares(new CTeNotaInfoSuplementares().setQrCode(new CTeGeraQRCode(config).getQRCode(documento)));
        } catch (Exception ex) {
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_INVALIDO, "Não foi possível gerar o QR Code do CT-e: " + ex.getMessage());
        }
    }

    /** Ponto de substituição nos testes. */
    WSFacade criarFacade(CTeConfig config) throws Exception {
        return new WSFacade(config);
    }
}
