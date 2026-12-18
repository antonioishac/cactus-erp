package br.com.cactuserp.pdv.config.log;

import ch.qos.logback.classic.pattern.ClassicConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;

/** {@code %ctx} no padrão do Logback: {@code [cx=CAIXA_01 op=tatiane cupom=123]}. */
public class ContextoConverter extends ClassicConverter {

    @Override
    public String convert(ILoggingEvent evento) {
        return "[cx=" + ContextoLog.caixa() + " op=" + ContextoLog.operador() + " cupom=" + ContextoLog.cupom() + "]";
    }
}
