package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import com.fincatto.documentofiscal.DFAmbiente;
import com.fincatto.documentofiscal.DFUnidadeFederativa;
import com.fincatto.documentofiscal.cte.CTeConfig;
import com.fincatto.documentofiscal.mdfe3.MDFeConfig;
import com.fincatto.documentofiscal.nfe.NFeConfig;
import org.springframework.stereotype.Component;

/**
 * Monta o {@link NFeConfig} de uma emissão e aplica a trava de produção ({@link FiscalProperties#permitirProducao()}).
 * Único ponto que decide ambiente/certificado/cadeia — o resto da camada recebe a configuração pronta.
 */
@Component
class NfeConfigFactory {

    private final FiscalProperties properties;
    private final CertificadoDigitalProvider certificadoProvider;
    private final CadeiaCertificadosProvider cadeiaProvider;
    private final TravaSomenteHomologacao travaHomologacao;

    NfeConfigFactory(FiscalProperties properties, CertificadoDigitalProvider certificadoProvider,
                     CadeiaCertificadosProvider cadeiaProvider, TravaSomenteHomologacao travaHomologacao) {
        this.travaHomologacao = travaHomologacao;
        this.properties = properties;
        this.certificadoProvider = certificadoProvider;
        this.cadeiaProvider = cadeiaProvider;
    }

    NFeConfig criar(AmbienteFiscal ambiente, EmpresaFiscalDTO emitente, EmpresaConfiguracaoFiscalDTO configuracao) {
        validar(ambiente, configuracao);
        return new CactusNFeConfig(
                uf(emitente),
                ambiente == AmbienteFiscal.PRODUCAO ? DFAmbiente.PRODUCAO : DFAmbiente.HOMOLOGACAO,
                certificadoProvider.obter(configuracao),
                cadeiaProvider.obter(ambiente));
    }

    /** Mesma regra e mesmo certificado, para o MDF-e (A3-06). */
    MDFeConfig criarMdfe(AmbienteFiscal ambiente, EmpresaFiscalDTO emitente, EmpresaConfiguracaoFiscalDTO configuracao) {
        validar(ambiente, configuracao);
        return new CactusMDFeConfig(
                uf(emitente),
                ambiente == AmbienteFiscal.PRODUCAO ? DFAmbiente.PRODUCAO : DFAmbiente.HOMOLOGACAO,
                certificadoProvider.obter(configuracao),
                cadeiaProvider.obter(ambiente));
    }

    /** Mesma regra e mesmo certificado, para o CT-e (A3-06). */
    CTeConfig criarCte(AmbienteFiscal ambiente, EmpresaFiscalDTO emitente, EmpresaConfiguracaoFiscalDTO configuracao) {
        validar(ambiente, configuracao);
        return new CactusCTeConfig(
                uf(emitente),
                ambiente == AmbienteFiscal.PRODUCAO ? DFAmbiente.PRODUCAO : DFAmbiente.HOMOLOGACAO,
                certificadoProvider.obter(configuracao),
                cadeiaProvider.obter(ambiente));
    }

    /** Emitente sem UF não monta configuração: erro de cadastro, antes de qualquer envio. */
    private static DFUnidadeFederativa uf(EmpresaFiscalDTO emitente) {
        if (emitente.uf() == null || emitente.uf().isBlank()) {
            throw new BusinessException(FiscalErrorCode.EMITENTE_SEM_UF);
        }
        return DFUnidadeFederativa.valueOfCodigo(emitente.uf());
    }

    private void validar(AmbienteFiscal ambiente, EmpresaConfiguracaoFiscalDTO configuracao) {
        // Primeiro a trava do alias: recusa antes de abrir token/PIN ou montar o cliente SEFAZ (defesa em profundidade).
        travaHomologacao.verificar(configuracao, ambiente);
        if (ambiente == AmbienteFiscal.PRODUCAO && !properties.permitirProducao()) {
            throw new BusinessException(FiscalErrorCode.EMISSAO_PRODUCAO_DESABILITADA);
        }
    }
}
