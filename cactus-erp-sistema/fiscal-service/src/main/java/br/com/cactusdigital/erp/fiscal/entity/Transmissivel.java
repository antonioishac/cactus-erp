package br.com.cactusdigital.erp.fiscal.entity;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Documento fiscal cuja transmissão (emissão ou evento) acontece fora da transação do banco. Enquanto a reserva estiver
 * vigente ninguém mais transmite nem altera o documento; vencida (queda no meio do envio), a operação pode ser retomada.
 */
public interface Transmissivel {

    /** Bem acima do tempo máximo de resposta da SEFAZ/ACBr. */
    Duration PRAZO_RESERVA = Duration.ofMinutes(5);

    SituacaoNotaFiscal getSituacao();

    void setSituacao(SituacaoNotaFiscal situacao);

    Instant getDataEmissao();

    void setDataEmissao(Instant dataEmissao);

    String getTransmissaoToken();

    void setTransmissaoToken(String token);

    Instant getTransmissaoEm();

    void setTransmissaoEm(Instant inicio);

    default boolean emTransmissao() {
        return getTransmissaoToken() != null && getTransmissaoEm().isAfter(Instant.now().minus(PRAZO_RESERVA));
    }

    default String reservarTransmissao() {
        String token = UUID.randomUUID().toString();
        setTransmissaoToken(token);
        setTransmissaoEm(Instant.now());
        return token;
    }

    default void liberarTransmissao() {
        setTransmissaoToken(null);
        setTransmissaoEm(null);
    }
}
