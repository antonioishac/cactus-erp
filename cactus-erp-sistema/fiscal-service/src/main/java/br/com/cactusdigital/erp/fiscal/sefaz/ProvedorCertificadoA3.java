package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.security.auth.login.LoginException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Base dos certificados A3 (token/cartão): a chave privada nunca sai do dispositivo e o PIN nunca passa por
 * configuração, variável de ambiente, argumento ou log.
 *
 * <p>Regras de segurança do token: <b>uma única tentativa por operação</b> e, depois de um PIN recusado, o alias fica
 * bloqueado neste processo (nenhuma nova abertura até reiniciar o serviço) — tokens bloqueiam após poucas tentativas
 * erradas e insistir seria destruir o token do titular. Token ausente não bloqueia (basta plugar), mas também não
 * repete sozinho.</p>
 */
abstract class ProvedorCertificadoA3 implements ProvedorCertificado {

    private static final Logger log = LoggerFactory.getLogger(ProvedorCertificadoA3.class);

    private final Set<String> aliasComPinRecusado = ConcurrentHashMap.newKeySet();

    /** Abre o KeyStore do dispositivo (uma tentativa). Qualquer exceção é classificada por {@link #traduzir}. */
    protected abstract KeyStore abrirKeyStore(String alias, FiscalProperties.Certificado configuracao) throws Exception;

    @Override
    public CertificadoDigitalProvider.CertificadoA1 obter(String alias, FiscalProperties.Certificado configuracao) {
        if (aliasComPinRecusado.contains(alias)) {
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_PIN_INVALIDO);
        }
        KeyStore keyStore;
        try {
            keyStore = abrirKeyStore(alias, configuracao);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw traduzir(alias, ex);
        }
        try {
            String aliasChave = selecionar(keyStore, configuracao);
            // Senha da chave vazia de propósito: com A3 quem autentica é o driver (Windows/PKCS#11), não a aplicação.
            return new CertificadoDigitalProvider.CertificadoA1(keyStore, "", aliasChave, (X509Certificate) keyStore.getCertificate(aliasChave));
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw traduzir(alias, ex);
        }
    }

    /** Escolhe a entrada com chave privada por thumbprint, depois por CN; sem filtro exige um único candidato. */
    String selecionar(KeyStore keyStore, FiscalProperties.Certificado configuracao) throws Exception {
        List<String> candidatos = new ArrayList<>();
        for (String a : Collections.list(keyStore.aliases())) {
            if (keyStore.isKeyEntry(a) && keyStore.getCertificate(a) instanceof X509Certificate cert && corresponde(cert, configuracao)) {
                candidatos.add(a);
            }
        }
        if (candidatos.isEmpty()) {
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_INVALIDO,
                    "Nenhum certificado com chave privada correspondente ao thumbprint/CN configurado foi encontrado no dispositivo");
        }
        if (candidatos.size() > 1) {
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_INVALIDO,
                    "Mais de um certificado corresponde à seleção: informe o thumbprint (ou um CN mais específico) no alias");
        }
        return candidatos.get(0);
    }

    private static boolean corresponde(X509Certificate cert, FiscalProperties.Certificado cfg) throws Exception {
        if (cfg.thumbprint() != null && !cfg.thumbprint().isBlank()) {
            String esperado = cfg.thumbprint().replaceAll("[^0-9A-Fa-f]", "").toLowerCase();
            String real = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(cert.getEncoded()));
            return real.equals(esperado);
        }
        if (cfg.cn() != null && !cfg.cn().isBlank()) {
            return cert.getSubjectX500Principal().getName().toLowerCase().contains(cfg.cn().trim().toLowerCase());
        }
        return true;
    }

    /** Classifica a falha sem repassar mensagem do driver (pode conter detalhes do dispositivo) e sem retry. */
    BusinessException traduzir(String alias, Throwable falha) {
        if (causadoPor(falha, LoginException.class) || mensagemContem(falha, "CKR_PIN", "PIN_INCORRECT", "PIN incorrect")) {
            aliasComPinRecusado.add(alias);
            log.warn("Certificado A3 '{}': PIN recusado — alias bloqueado neste processo para não bloquear o token", alias);
            return new BusinessException(FiscalErrorCode.CERTIFICADO_PIN_INVALIDO);
        }
        if (mensagemContem(falha, "TOKEN_NOT_PRESENT", "No token present", "SLOT_ID_INVALID", "token", "slot")) {
            log.warn("Certificado A3 '{}': token/driver indisponível ({})", alias, falha.getClass().getSimpleName());
            return new BusinessException(FiscalErrorCode.CERTIFICADO_TOKEN_INDISPONIVEL);
        }
        log.warn("Certificado A3 '{}': falha ao abrir o dispositivo ({})", alias, falha.getClass().getSimpleName());
        return new BusinessException(FiscalErrorCode.CERTIFICADO_INVALIDO,
                "Não foi possível abrir o certificado A3 '" + alias + "' (" + falha.getClass().getSimpleName() + ")");
    }

    private static boolean causadoPor(Throwable falha, Class<? extends Throwable> tipo) {
        for (Throwable t = falha; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (tipo.isInstance(t)) {
                return true;
            }
        }
        return false;
    }

    private static boolean mensagemContem(Throwable falha, String... trechos) {
        for (Throwable t = falha; t != null; t = t.getCause() == t ? null : t.getCause()) {
            String msg = t.getMessage();
            if (msg != null) {
                for (String trecho : trechos) {
                    if (msg.toLowerCase().contains(trecho.toLowerCase())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
