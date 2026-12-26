package br.com.cactusdigital.erp.common.security;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Type;
import java.util.Collection;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;

/** {@code empresaId} no corpo da requisição também precisa ser o do usuário. */
@ControllerAdvice
public class CorpoEmpresaAdvice extends RequestBodyAdviceAdapter {

    private final boolean ligado;

    public CorpoEmpresaAdvice(ObjectProvider<IsolamentoEmpresaConfig.Marcador> marcador) {
        this.ligado = marcador.getIfAvailable() != null;
    }

    @Override
    public boolean supports(MethodParameter parametro, Type tipo, Class<? extends HttpMessageConverter<?>> conversor) {
        return ligado;
    }

    @Override
    public Object afterBodyRead(Object corpo, HttpInputMessage mensagem, MethodParameter parametro, Type tipo,
            Class<? extends HttpMessageConverter<?>> conversor) {
        if (corpo instanceof Collection<?> itens) {
            itens.forEach(CorpoEmpresaAdvice::validar);
        } else {
            validar(corpo);
        }
        return corpo;
    }

    private static void validar(Object corpo) {
        for (Method metodo : corpo.getClass().getMethods()) {
            if (metodo.getParameterCount() == 0
                    && (metodo.getName().equals("empresaId") || metodo.getName().equals("getEmpresaId"))) {
                try {
                    metodo.setAccessible(true);
                    if (metodo.invoke(corpo) instanceof Number empresaId) {
                        EscopoEmpresa.exigir(empresaId.longValue());
                    }
                } catch (IllegalAccessException | InvocationTargetException e) {
                    throw new IllegalStateException(e);
                }
                return;
            }
        }
    }
}
