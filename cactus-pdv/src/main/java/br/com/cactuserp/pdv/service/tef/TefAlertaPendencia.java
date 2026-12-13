package br.com.cactuserp.pdv.service.tef;

/**
 * Texto/visibilidade do alerta de transações TEF pendentes na tela principal (view-model sem JavaFX).
 *
 * @param incertas  INICIADA/INCERTA: resultado desconhecido no host
 * @param aprovadas APROVADA sem CNF/NCN
 */
public record TefAlertaPendencia(long incertas, long aprovadas, boolean tefAtivo) {

    public long total() {
        return incertas + aprovadas;
    }

    public boolean visivel() {
        return total() > 0;
    }

    public String texto() {
        if (!visivel()) {
            return "";
        }
        StringBuilder sb = new StringBuilder("TEF: ").append(total())
                .append(total() == 1 ? " transação pendente" : " transações pendentes");
        if (incertas > 0 && aprovadas > 0) {
            sb.append(" (").append(incertas).append(" incerta(s), ").append(aprovadas).append(" aprovada(s) sem confirmação)");
        } else if (incertas > 0) {
            sb.append(" (resultado incerto no host)");
        } else {
            sb.append(" (aprovada sem confirmação)");
        }
        if (!tefAtivo) {
            sb.append(" - TEF desligado neste terminal, não é possível resolver.");
        }
        return sb.toString();
    }

    /** "Resolver agora" só faz sentido com TEF ativo. */
    public boolean podeResolver() {
        return visivel() && tefAtivo;
    }
}
