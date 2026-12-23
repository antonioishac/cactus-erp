package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Trava "somente homologação" por alias (A3-02). Um alias com {@code somente-homologacao=true} (padrão para A3) recusa
 * toda emissão, cancelamento, inutilização, CC-e ou consulta em produção ({@code tpAmb=1}) com 422
 * {@code FISCAL_CERTIFICADO_SOMENTE_HOMOLOGACAO}.
 *
 * <p>Defesa em profundidade: chamada na camada de serviço (antes de qualquer trabalho) e em {@link NfeConfigFactory}
 * (antes de abrir o token e montar o cliente SEFAZ). Desligar a trava num A3 exige
 * {@code justificativa-liberacao-producao} preenchida e deixa um aviso de auditoria em <b>cada</b> uso; sem a
 * justificativa a trava continua valendo.</p>
 */
@Component
public class TravaSomenteHomologacao {

    private static final Logger log = LoggerFactory.getLogger(TravaSomenteHomologacao.class);
    private static final String TIPO_A3 = "A3";

    private final FiscalProperties properties;

    public TravaSomenteHomologacao(FiscalProperties properties) {
        this.properties = properties;
    }

    public void verificar(EmpresaConfiguracaoFiscalDTO configuracao, AmbienteFiscal ambiente) {
        if (ambiente != AmbienteFiscal.PRODUCAO || configuracao == null) {
            return;
        }
        String alias = configuracao.certificadoAlias();
        FiscalProperties.Certificado entrada = alias == null ? null : properties.certificados().get(alias);
        boolean a3 = TIPO_A3.equals(configuracao.tipoCertificado()) || (entrada != null && entrada.tipoEfetivo().isA3());
        if (entrada == null) {
            // Configuração A3 sem alias resolvível: fail-closed (nunca presumir que produção é permitida).
            if (a3) {
                throw new BusinessException(FiscalErrorCode.CERTIFICADO_SOMENTE_HOMOLOGACAO);
            }
            return;
        }
        if (entrada.somenteHomologacaoEfetivo()) {
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_SOMENTE_HOMOLOGACAO);
        }
        if (a3) {
            registrarLiberacao(alias, entrada);
        }
    }

    /**
     * Variante para os caminhos que passam pelo ACBr Monitor (NFC-e, CT-e, MDF-e, NFS-e): o certificado efetivamente
     * usado fica no {@code ACBrMonitor.ini}, que o fiscal-service não enxerga. Por isso, além da regra de
     * {@link #verificar}, <b>toda</b> empresa configurada com certificado A3 (tipo {@code A3} ou alias A3) é recusada em
     * produção, mesmo que a trava do alias tenha sido liberada. Vale tanto para o ambiente do documento quanto para o
     * ambiente corrente da configuração fiscal da empresa (é ele que o ACBr tende a usar).
     */
    public void verificarViaAcbr(EmpresaConfiguracaoFiscalDTO configuracao, AmbienteFiscal ambiente) {
        if (configuracao == null) {
            return;
        }
        boolean producao = ambiente == AmbienteFiscal.PRODUCAO || "PRODUCAO".equalsIgnoreCase(configuracao.ambienteFiscal());
        if (!producao) {
            return;
        }
        String alias = configuracao.certificadoAlias();
        FiscalProperties.Certificado entrada = alias == null ? null : properties.certificados().get(alias);
        boolean a3 = TIPO_A3.equals(configuracao.tipoCertificado()) || (entrada != null && entrada.tipoEfetivo().isA3());
        if (a3) {
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_SOMENTE_HOMOLOGACAO,
                    "Certificado A3 só é permitido em homologação; o caminho ACBr Monitor não controla o certificado usado, por isso produção é recusada");
        }
        verificar(configuracao, AmbienteFiscal.PRODUCAO);
    }

    private void registrarLiberacao(String alias, FiscalProperties.Certificado entrada) {
        String justificativa = entrada.justificativaLiberacaoProducao();
        if (justificativa == null || justificativa.isBlank()) {
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_SOMENTE_HOMOLOGACAO,
                    "A trava somente-homologacao do alias A3 '" + alias + "' foi desligada sem justificativa-liberacao-producao: mantida");
        }
        log.warn("AUDITORIA FISCAL: alias A3 '{}' usado em PRODUÇÃO com a trava somente-homologacao desligada. Justificativa: {}",
                alias, justificativa);
    }
}
