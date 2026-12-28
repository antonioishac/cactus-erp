package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Resolve o certificado de uma empresa a partir do {@code certificadoAlias} da configuração fiscal dela. Cada alias em
 * {@code cactus.fiscal.certificados.<alias>} declara seu {@link TipoCertificado} e é aberto pelo
 * {@link ProvedorCertificado} correspondente: A1 por arquivo (padrão) ou A3 (Windows-MY/PKCS#11). O banco só guarda o
 * alias; segredos (senha A1) vêm do ambiente e o PIN A3 nunca é configurável.
 *
 * <p>Só o A1 é cacheado (arquivo imutável). O A3 é reaberto a cada operação — token pode ser removido — e cada abertura
 * é uma tentativa única (ver {@link ProvedorCertificadoA3}).</p>
 */
@Component
public class CertificadoDigitalProvider {

    private static final String TIPO_A3 = "A3";

    private final FiscalProperties properties;
    private final Map<TipoCertificado, ProvedorCertificado> provedores = new EnumMap<>(TipoCertificado.class);
    private final Map<String, CertificadoA1> cacheA1 = new ConcurrentHashMap<>();

    public CertificadoDigitalProvider(FiscalProperties properties, List<ProvedorCertificado> provedores) {
        this.properties = properties;
        provedores.forEach(p -> this.provedores.put(p.tipo(), p));
    }

    public CertificadoA1 obter(EmpresaConfiguracaoFiscalDTO configuracao) {
        String alias = configuracao.certificadoAlias();
        if (alias == null || alias.isBlank()) {
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_NAO_CONFIGURADO,
                    "A configuração fiscal da empresa #" + configuracao.empresaId() + " não tem certificadoAlias");
        }
        FiscalProperties.Certificado entrada = properties.certificados().get(alias);
        if (entrada == null) {
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_NAO_CONFIGURADO,
                    "Certificado '" + alias + "' não encontrado em cactus.fiscal.certificados (segredos vêm do ambiente)");
        }
        TipoCertificado tipo = entrada.tipoEfetivo();
        if (tipo.isA3() != TIPO_A3.equals(configuracao.tipoCertificado())) {
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_INVALIDO,
                    "O tipo do certificado da empresa (" + configuracao.tipoCertificado() + ") não combina com o alias '" + alias + "' (" + tipo + ")");
        }
        ProvedorCertificado provedor = provedores.get(tipo);
        if (provedor == null) {
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_A3_NAO_SUPORTADO);
        }
        CertificadoA1 certificado = tipo.isA3() ? provedor.obter(alias, entrada)
                : cacheA1.computeIfAbsent(alias, a -> provedor.obter(a, entrada));
        if (certificado.certificado().getNotAfter().toInstant().isBefore(Instant.now())) {
            cacheA1.remove(alias);
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_INVALIDO,
                    "Certificado '" + alias + "' vencido em " + certificado.certificado().getNotAfter().toInstant());
        }
        return certificado;
    }

    /** Certificado aberto: {@code keyStore}+{@code aliasChave} é o que a biblioteca de NF-e consome (A1 ou A3). */
    /**
     * Fim da validade do certificado A1 configurado, inclusive se já venceu. Vazio para A3: não abre token nem pede PIN.
     * Relê o arquivo (sem cache) para refletir um certificado trocado.
     */
    public java.util.Optional<Instant> validadeA1(EmpresaConfiguracaoFiscalDTO configuracao) {
        String alias = configuracao.certificadoAlias();
        FiscalProperties.Certificado entrada = alias == null ? null : properties.certificados().get(alias);
        if (entrada == null) {
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_NAO_CONFIGURADO);
        }
        if (TIPO_A3.equals(configuracao.tipoCertificado()) || entrada.tipoEfetivo().isA3()) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(provedores.get(entrada.tipoEfetivo()).obter(alias, entrada)
                .certificado().getNotAfter().toInstant());
    }

    public record CertificadoA1(KeyStore keyStore, String senha, String aliasChave, X509Certificate certificado) {
    }
}
