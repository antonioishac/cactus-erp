package br.com.cactuserp.pdv.service.tef;

import br.com.cactuserp.pdv.service.TefHiperlinkClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Escolhe o {@link ClienteTef} pelo modo {@code cactus.pdv.tef.modo}: {@code desligado} (padrão — pagamentos TEF são
 * recusados com mensagem clara, nunca "aprovados" sem TEF), {@code simulado} ou {@code hiperlink}.
 */
@Component
public class ClienteTefProvider {

    private static final Logger LOGGER = LoggerFactory.getLogger(ClienteTefProvider.class);

    private final String modo;
    private final TefHiperlinkClient hiperlink;
    private final ClienteTefSimulado simulado = new ClienteTefSimulado();

    public ClienteTefProvider(@Value("${cactus.pdv.tef.modo:desligado}") String modo, TefHiperlinkClient hiperlink) {
        this.modo = modo == null ? "desligado" : modo.trim().toLowerCase();
        this.hiperlink = hiperlink;
        if ("simulado".equals(this.modo)) {
            LOGGER.warn("TEF em modo SIMULADO — nenhuma transação real é processada. Não use em produção.");
        }
    }

    public Optional<ClienteTef> atual() {
        return switch (modo) {
            case "simulado" -> Optional.of(simulado);
            case "hiperlink" -> Optional.of(hiperlink);
            default -> Optional.empty();
        };
    }

    public ClienteTef exigir() {
        return atual().orElseThrow(() -> new TefException(
                "TEF não está habilitado neste terminal (cactus.pdv.tef.modo). Pagamento com cartão/PIX indisponível."));
    }
}
