package br.com.cactuserp.pdv.service;

import br.com.cactuserp.pdv.service.dto.SituacaoSincronizacao;
import br.com.cactuserp.pdv.service.dto.SituacaoSincronizacao.Estado;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * Estado em memória da sincronização (último sucesso / último erro / rodando agora) que
 * alimenta o indicador visível no PDV. Não persiste nada: ao reiniciar volta a "sem
 * rodada ainda" e o pull agendado preenche de novo.
 */
@Component
public class EstadoSincronizacao {

    private final boolean habilitado;
    private final String lojaId;
    private final String clientId;
    private final String clientSecret;

    private volatile Instant ultimoSucesso;
    private volatile String ultimoErro;
    private volatile boolean sincronizando;

    public EstadoSincronizacao(@Value("${cactus.pdv.sync.habilitado:false}") boolean habilitado,
                               @Value("${cactus.pdv.sync.loja-id:}") String lojaId,
                               @Value("${cactus.pdv.sync.client-id:}") String clientId,
                               @Value("${cactus.pdv.sync.client-secret:}") String clientSecret) {
        this.habilitado = habilitado;
        this.lojaId = lojaId;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    public void iniciou() { sincronizando = true; }

    public void sucesso(Instant quando) {
        ultimoSucesso = quando;
        ultimoErro = null;
        sincronizando = false;
    }

    public void erro(String mensagem) {
        ultimoErro = causaCurta(mensagem);
        sincronizando = false;
    }

    public SituacaoSincronizacao situacao(Instant agora) {
        if (!habilitado) {
            return new SituacaoSincronizacao(Estado.DESLIGADA, "Sincronização desligada — produtos do ERP não serão atualizados");
        }
        if (vazio(lojaId) || vazio(clientId) || vazio(clientSecret)) {
            return new SituacaoSincronizacao(Estado.ERRO, "Sincronização sem loja/client/secret configurados (sync.env)");
        }
        if (sincronizando) return new SituacaoSincronizacao(Estado.SINCRONIZANDO, "Sincronizando com o ERP...");
        if (ultimoErro != null) return new SituacaoSincronizacao(Estado.ERRO, "Sincronização com erro: " + ultimoErro);
        if (ultimoSucesso == null) return new SituacaoSincronizacao(Estado.SINCRONIZANDO, "Aguardando a primeira sincronização...");
        long min = Math.max(0, Duration.between(ultimoSucesso, agora).toMinutes());
        return new SituacaoSincronizacao(Estado.OK, min == 0 ? "Sincronizado agora há pouco" : "Sincronizado há " + min + " min");
    }

    /** Causa curta (sem corpo de resposta, token ou segredo) a partir da mensagem das exceções do cliente HTTP. */
    static String causaCurta(String mensagem) {
        if (mensagem == null || mensagem.isBlank()) return "falha desconhecida";
        String m = mensagem.toLowerCase();
        if (m.contains("servidor de autenticação") && m.contains("comunicação")) return "servidor de login (token) inalcançável";
        if (m.contains("autenticação no erp falhou")) return "client ou secret inválido";
        if (m.contains("falha de comunicação")) return "ERP inalcançável";
        if (m.contains("respondeu 403")) return "loja sem permissão no ERP (403)";
        if (m.contains("respondeu 401")) return "ERP recusou o token (401)";
        String semDetalhe = mensagem.split(":")[0];
        return semDetalhe.length() <= 80 ? semDetalhe : semDetalhe.substring(0, 80);
    }

    private static boolean vazio(String s) { return s == null || s.isBlank(); }
}
