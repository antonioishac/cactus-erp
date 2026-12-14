package br.com.cactuserp.pdv.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Terminal de autoatendimento: com {@code cactus.pdv.quiosque.habilitado=true}, depois do login a tela de
 * venda é a do quiosque. O atendente pode sair para o PDV completo; o próximo login volta ao quiosque.
 */
@Component
public class QuiosqueModo {

    private final boolean habilitado;
    private boolean suspenso;

    public QuiosqueModo(@Value("${cactus.pdv.quiosque.habilitado:false}") boolean habilitado) {
        this.habilitado = habilitado;
    }

    public boolean ativo() {
        return habilitado && !suspenso;
    }

    public void suspender() {
        suspenso = true;
    }

    public void retomar() {
        suspenso = false;
    }
}
