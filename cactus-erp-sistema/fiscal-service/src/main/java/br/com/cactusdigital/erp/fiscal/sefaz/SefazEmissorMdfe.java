package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.entity.MdfeCabecalho;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import com.fincatto.documentofiscal.DFUnidadeFederativa;
import com.fincatto.documentofiscal.mdfe3.MDFeConfig;
import com.fincatto.documentofiscal.mdfe3.classes.MDFProtocoloInfo;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFe;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoSuplementar;
import com.fincatto.documentofiscal.mdfe3.utils.MDFGeraQRCode;
import com.fincatto.documentofiscal.mdfe3.classes.nota.consulta.MDFeNotaConsultaRetorno;
import com.fincatto.documentofiscal.mdfe3.classes.nota.envio.MDFEnvioRetorno;
import com.fincatto.documentofiscal.mdfe3.classes.nota.evento.MDFeInfoEventoRetorno;
import com.fincatto.documentofiscal.mdfe3.classes.nota.evento.MDFeRetorno;
import com.fincatto.documentofiscal.mdfe3.webservices.WSFacade;
import java.time.Instant;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.xml.sax.SAXException;

/**
 * MDF-e direto no autorizador da SEFAZ, pela biblioteca {@code com.github.wmixvideo:nfe} (pacote {@code mdfe3}; sem
 * ACBr Monitor). Provedor padrão; o ACBr é o fallback ({@code cactus.fiscal.mdfe.provedor=acbr}).
 *
 * <p>Autorização em modo síncrono (um MDF-e por requisição): a biblioteca assina, valida no XSD <b>antes</b> de
 * qualquer rede (erro vira 422 e nada é enviado) e transmite. Duplicidade (cStat 204) é reconciliada por consulta à
 * chave, como na NF-e. A trava somente-homologação é aplicada por {@link NfeConfigFactory} antes de abrir certificado
 * ou montar o cliente SEFAZ.</p>
 */
@Component
@ConditionalOnProperty(name = "cactus.fiscal.mdfe.provedor", havingValue = "sefaz", matchIfMissing = true)
class SefazEmissorMdfe implements EmissorMdfe {

    private static final Logger log = LoggerFactory.getLogger(SefazEmissorMdfe.class);
    private static final String AUTORIZADO = "100";
    private static final String DUPLICIDADE = "204";
    /** O reenvio de um documento em ERRO pode estourar o prazo da data de emissão tendo sido autorizado antes. */
    private static final String EMISSAO_ATRASADA = "228";
    private static final String EVENTO_REGISTRADO = "135";

    private final NfeConfigFactory configFactory;
    private final MdfeDocumentoBuilder documentoBuilder;

    SefazEmissorMdfe(NfeConfigFactory configFactory, MdfeDocumentoBuilder documentoBuilder) {
        this.configFactory = configFactory;
        this.documentoBuilder = documentoBuilder;
    }

    @Override
    public RetornoMdfe autorizar(MdfeCabecalho mdfe, EmpresaFiscalDTO emitente, EmpresaConfiguracaoFiscalDTO configuracao) {
        MDFeConfig config = configFactory.criarMdfe(mdfe.getAmbiente(), emitente, configuracao);
        MDFe documento = montar(mdfe, emitente);
        String chave = documento.getInfo().getChaveAcesso();
        qrCode(documento, config);

        return comFacade(config, chave, facade -> {
            MDFEnvioRetorno retorno = facade.envioRecepcaoSinc(documento).getRetorno();
            MDFProtocoloInfo protocolo = retorno.getMdfProtocolo() != null ? retorno.getMdfProtocolo().getProtocoloInfo() : null;
            String status = protocolo != null ? protocolo.getStatus() : retorno.getStatus();
            String motivo = protocolo != null ? protocolo.getMotivo() : retorno.getMotivo();
            if (DUPLICIDADE.equals(status) || EMISSAO_ATRASADA.equals(status)) {
                return reconciliarDuplicidade(facade, chave, status, motivo);
            }
            if (AUTORIZADO.equals(status) && protocolo != null) {
                return new RetornoMdfe(RetornoMdfe.Resultado.AUTORIZADO, chave, protocolo.getNumeroProtocolo(), status, motivo);
            }
            return new RetornoMdfe(RetornoMdfe.Resultado.REJEITADO, chave, null, status, motivo);
        });
    }

    @Override
    public RetornoEventoSefaz encerrar(MdfeCabecalho mdfe, EmpresaFiscalDTO emitente, EmpresaConfiguracaoFiscalDTO configuracao) {
        MDFeConfig config = configFactory.criarMdfe(mdfe.getAmbiente(), emitente, configuracao);
        return comFacade(config, mdfe.getChaveAcesso(), facade -> interpretar(facade.encerramento(
                mdfe.getChaveAcesso(), mdfe.getProtocoloAutorizacao(), String.valueOf(mdfe.getMunicipioEncerramentoCodigoIbge()),
                mdfe.getDataEncerramento() != null ? mdfe.getDataEncerramento() : LocalDate.now(),
                DFUnidadeFederativa.valueOfCodigo(mdfe.getUf()))));
    }

    @Override
    public RetornoEventoSefaz cancelar(MdfeCabecalho mdfe, EmpresaFiscalDTO emitente, EmpresaConfiguracaoFiscalDTO configuracao) {
        MDFeConfig config = configFactory.criarMdfe(mdfe.getAmbiente(), emitente, configuracao);
        return comFacade(config, mdfe.getChaveAcesso(), facade -> interpretar(facade.cancelaMdfe(
                mdfe.getChaveAcesso(), mdfe.getProtocoloAutorizacao(), mdfe.getJustificativaCancelamento())));
    }

    static RetornoEventoSefaz interpretar(MDFeRetorno retorno) {
        MDFeInfoEventoRetorno info = retorno == null ? null : retorno.getEventoRetorno();
        if (info == null) {
            return new RetornoEventoSefaz(false, null, "Resposta da SEFAZ sem retorno do evento", null, null, null);
        }
        String status = String.valueOf(info.getCodigoStatus());
        boolean registrado = EVENTO_REGISTRADO.equals(status);
        return new RetornoEventoSefaz(registrado, status, info.getMotivo(), info.getNumeroProtocolo(),
                info.getDataHoraRegistro() != null ? info.getDataHoraRegistro().toInstant() : (registrado ? Instant.now() : null), null);
    }

    private RetornoMdfe reconciliarDuplicidade(WSFacade facade, String chave, String status, String motivo) throws Exception {
        MDFeNotaConsultaRetorno consulta = facade.consultaMdfe(chave);
        MDFProtocoloInfo protocolo = consulta.getProtocolo() != null ? consulta.getProtocolo().getProtocoloInfo() : null;
        if (protocolo != null && AUTORIZADO.equals(protocolo.getStatus())) {
            log.info("MDF-e {}: duplicidade reconciliada pela consulta (cStat {})", chave, protocolo.getStatus());
            return new RetornoMdfe(RetornoMdfe.Resultado.AUTORIZADO, chave, protocolo.getNumeroProtocolo(), protocolo.getStatus(), protocolo.getMotivo());
        }
        return new RetornoMdfe(RetornoMdfe.Resultado.REJEITADO, chave, null, status,
                motivo + " | consulta: " + consulta.getStatus() + " " + consulta.getMotivo());
    }

    private MDFe montar(MdfeCabecalho mdfe, EmpresaFiscalDTO emitente) {
        try {
            return documentoBuilder.construir(mdfe, emitente);
        } catch (BusinessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            // Os setters da biblioteca validam tamanho/formato de cada campo do leiaute.
            throw new BusinessException(FiscalErrorCode.DOCUMENTO_FISCAL_INVALIDO, ex.getMessage());
        }
    }

    /**
     * Abre o {@link WSFacade}, executa uma chamada e traduz as falhas no padrão do módulo: preparar a conexão/certificado
     * → {@code CERTIFICADO_INVALIDO}; validador de leiaute da biblioteca (nada foi enviado) → {@code DOCUMENTO_FISCAL_INVALIDO};
     * qualquer outra falha → {@link FalhaComunicacaoSefazException}.
     */
    private <T> T comFacade(MDFeConfig config, String referencia, Chamada<T> chamada) {
        WSFacade facade;
        try {
            facade = criarFacade(config);
        } catch (Exception ex) {
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_INVALIDO, "Não foi possível preparar a conexão com a SEFAZ: " + ex.getMessage());
        }
        try (facade) {
            return chamada.executar(facade);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            throw new BusinessException(FiscalErrorCode.DOCUMENTO_FISCAL_INVALIDO, ex.getMessage());
        } catch (SAXException ex) {
            throw new BusinessException(FiscalErrorCode.DOCUMENTO_FISCAL_INVALIDO, "XSD: " + ex.getMessage());
        } catch (Exception ex) {
            log.warn("MDF-e {}: SEFAZ sem resposta utilizável", referencia, ex);
            throw new FalhaComunicacaoSefazException(referencia, ex);
        }
    }

    /** {@code infMDFeSupl/qrCodMDFe} (rejeições 480/479/481): portal nacional (SVRS) para todas as UFs. */
    static void qrCode(MDFe documento, MDFeConfig config) {
        try {
            MDFInfoSuplementar suplemento = new MDFInfoSuplementar();
            suplemento.setQrCodMDFe(new MDFGeraQRCode(documento, config).getQRCode());
            documento.setMdfInfoSuplementar(suplemento);
        } catch (Exception ex) {
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_INVALIDO, "Não foi possível gerar o QR Code do MDF-e: " + ex.getMessage());
        }
    }

    /** Ponto de substituição nos testes. */
    WSFacade criarFacade(MDFeConfig config) throws Exception {
        return new WSFacade(config);
    }

    @FunctionalInterface
    private interface Chamada<T> {
        T executar(WSFacade facade) throws Exception;
    }
}
