package br.com.cactuserp.pdv.config.log;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.pattern.CompositeConverter;

/** {@code %mask(...)} no padrão do Logback: aplica {@link MascaraDados} ao texto já renderizado (mensagem ou exceção). */
public class MascaraDadosConverter extends CompositeConverter<ILoggingEvent> {

    @Override
    protected String transform(ILoggingEvent evento, String texto) {
        return MascaraDados.aplicar(texto);
    }
}
