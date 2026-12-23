package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.TipoManifestacao;
import com.fincatto.documentofiscal.nfe.NFeConfig;
import com.fincatto.documentofiscal.nfe400.classes.evento.NFEnviaEventoRetorno;
import com.fincatto.documentofiscal.nfe400.classes.evento.NFEventoRetorno;
import com.fincatto.documentofiscal.nfe400.classes.evento.NFInfoEventoRetorno;
import com.fincatto.documentofiscal.nfe400.classes.evento.manifestacaodestinatario.NFTipoEventoManifestacaoDestinatario;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.List;
import org.springframework.stereotype.Component;

/** Manifestação do destinatário direto no Ambiente Nacional, pela {@code wmixvideo/nfe}. */
@Component
class SefazManifestacaoDestinatario implements ManifestacaoDestinatario {

    private static final int LOTE_EVENTO_PROCESSADO = 128;
    private static final int EVENTO_REGISTRADO_E_VINCULADO = 135;
    /** Duplicidade de evento: a SEFAZ já tinha esta manifestação, então o efeito desejado já existe. */
    private static final int DUPLICIDADE_DE_EVENTO = 573;

    private final NfeConfigFactory configFactory;
    private final ExecutorWsFacade executor;

    SefazManifestacaoDestinatario(NfeConfigFactory configFactory, ExecutorWsFacade executor) {
        this.configFactory = configFactory;
        this.executor = executor;
    }

    @Override
    public RetornoEventoSefaz manifestar(AmbienteFiscal ambiente, EmpresaFiscalDTO destinatario, EmpresaConfiguracaoFiscalDTO configuracao,
                                         String chaveAcesso, TipoManifestacao tipo, String justificativa) {
        NFeConfig config = configFactory.criar(ambiente, destinatario, configuracao);
        String cnpj = destinatario.cnpj() == null ? "" : destinatario.cnpj().replaceAll("\\D", "");
        NFTipoEventoManifestacaoDestinatario tipoLib = tipoDaBiblioteca(tipo);
        String motivo = tipo.exigeJustificativa() ? justificativa : null;
        NFEnviaEventoRetorno lote = executor.executar(config, "manifestação " + tipo.codigo(),
                facade -> facade.manifestaDestinatarioNota(chaveAcesso, tipoLib, motivo, cnpj));
        return interpretar(lote);
    }

    static RetornoEventoSefaz interpretar(NFEnviaEventoRetorno lote) {
        String xml = xmlOuNulo(lote);
        if (lote.getCodigoStatusReposta() == null || lote.getCodigoStatusReposta() != LOTE_EVENTO_PROCESSADO) {
            return new RetornoEventoSefaz(false, String.valueOf(lote.getCodigoStatusReposta()), lote.getMotivo(), null, null, xml);
        }
        List<NFEventoRetorno> eventos = lote.getEventoRetorno();
        NFInfoEventoRetorno evento = eventos == null || eventos.isEmpty() ? null : eventos.get(0).getInfoEventoRetorno();
        if (evento == null) {
            return new RetornoEventoSefaz(false, String.valueOf(lote.getCodigoStatusReposta()), "Lote processado sem retorno do evento", null, null, xml);
        }
        Integer status = evento.getCodigoStatus();
        boolean registrado = status != null && (status == EVENTO_REGISTRADO_E_VINCULADO || status == DUPLICIDADE_DE_EVENTO);
        ZonedDateTime registro = evento.getDataHoraRegistro();
        return new RetornoEventoSefaz(registrado, String.valueOf(status), evento.getMotivo(), evento.getNumeroProtocolo(),
                registro == null ? Instant.now() : registro.toInstant(), xml);
    }

    /** A serialização da biblioteca exige o objeto completo; o XML é só evidência, então sua falta não pode derrubar o registro. */
    private static String xmlOuNulo(NFEnviaEventoRetorno lote) {
        try {
            return lote.toString();
        } catch (RuntimeException ex) {
            return null;
        }
    }

    static NFTipoEventoManifestacaoDestinatario tipoDaBiblioteca(TipoManifestacao tipo) {
        return switch (tipo) {
            case CIENCIA -> NFTipoEventoManifestacaoDestinatario.CIENCIA_DA_EMISSAO;
            case CONFIRMACAO -> NFTipoEventoManifestacaoDestinatario.CONFIRMACAO_DA_OPERACAO;
            case DESCONHECIMENTO -> NFTipoEventoManifestacaoDestinatario.DESCONHECIMENTO_DA_OPERACAO;
            case NAO_REALIZADA -> NFTipoEventoManifestacaoDestinatario.OPERACAO_NAO_REALIZADA;
        };
    }
}
