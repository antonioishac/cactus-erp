package br.com.cactuserp.pdv.service;

import br.com.cactuserp.pdv.service.MontadorPayloadErp.EnvioBloqueadoException;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Envio PDV → ERP ({@code POST /api/v1/sync/lotes}) por uma fila local
 * ({@code SINCRONIZACAO_ENVIO}, padrão outbox).
 *
 * <h3>Coleta</h3>
 * Um coletor varre as tabelas de operação a partir de
 * {@code cactus.pdv.sync.envio.a-partir-de} e enfileira cada linha ainda não
 * enfileirada (chave única tipo + id local). O código que registra venda,
 * sangria etc. não muda: o envio é um leitor das tabelas, e o que aconteceu
 * com o PDV desligado da rede é enviado depois.
 * <ul>
 *   <li>Venda: só a que foi finalizada um dia ({@code F}/{@code P}, ou {@code C}
 *       com data de cancelamento). Cupom aberto e abortado nunca existiu como
 *       venda e não vai.</li>
 *   <li>Cancelamento de venda: só quando a venda já foi ENVIADA como fechada.
 *       Se foi cancelada antes de sair, a própria venda vai como cancelada.</li>
 *   <li>Devolução: só depois da venda enfileirada; se a venda saiu
 *       cancelada, a devolução é dispensada (o ERP não aceita devolução de
 *       venda cancelada e o estoque já volta pelo movimento).</li>
 * </ul>
 *
 * <h3>Envio</h3>
 * Lotes de até {@code cactus.pdv.sync.envio.tamanho-lote} por tipo, na ordem
 * de dependência (abertura antes de venda, venda antes de devolução...). O
 * {@code idOrigem} leva o dispositivo ({@code CAIXA01:V:43}) para dois PDVs da
 * mesma loja não colidirem no ERP. Resultado por item: {@code ACEITO} →
 * enviado; {@code REJEITADO} → fica rejeitado com o motivo (erro de formato ou
 * id de origem já usado por outro registro; precisa de correção). Falha de rede → continua pendente e repete. Reenviar
 * é seguro: o ERP deduplica pela chave loja+dispositivo+tipo+idOrigem.
 *
 * <p>Status: {@code P} pendente | {@code E} enviado | {@code R} rejeitado |
 * {@code B} bloqueado (falta vínculo {@code ID_ERP}/configuração; tentado de
 * novo a cada rodada) | {@code D} dispensado.
 */
@Service
public class SincronizacaoEnvioService {

    private static final Logger LOGGER = LoggerFactory.getLogger(SincronizacaoEnvioService.class);

    /** Tipo de registro do ERP → prefixo do idOrigem, na ordem de envio. */
    static final Map<String, String> PREFIXOS = new LinkedHashMap<>();

    static {
        PREFIXOS.put("ABERTURA_CAIXA", "AB");
        PREFIXOS.put("SUPRIMENTO", "SU");
        PREFIXOS.put("VENDA_PDV", "V");
        PREFIXOS.put("DEVOLUCAO_PDV", "DV");
        PREFIXOS.put("CANCELAMENTO_VENDA_PDV", "CV");
        PREFIXOS.put("SANGRIA", "SA");
        PREFIXOS.put("FIADO_LANCAMENTO", "FI");
        PREFIXOS.put("ESTOQUE_MOVIMENTO", "EM");
        PREFIXOS.put("CONFERENCIA_CAIXA", "CC");
        PREFIXOS.put("FECHAMENTO_CAIXA", "FC");
        PREFIXOS.put("LOG_ERRO_PDV", "LE");
        PREFIXOS.put("INTERVENCAO_PDV", "IN");
    }

    private static final int MAXIMO_RODADAS = 50;
    private static final int TENTATIVAS_REJEITADO = 5;
    private static final int INTERVALO_REJEITADO_MIN = 10;

    private final ErpSincronizacaoClient client;
    private final MontadorPayloadErp montador;
    private final JdbcTemplate jdbc;
    private final boolean habilitado;
    private final Long lojaId;
    private final String dispositivoBase;
    /** Nome do dispositivo + identidade deste banco; resolvido no primeiro uso, ver {@link #dispositivoId()}. */
    private volatile String dispositivoResolvido;
    private final LocalDate aPartirDe;
    private final int tamanhoLote;

    public SincronizacaoEnvioService(ErpSincronizacaoClient client, MontadorPayloadErp montador, JdbcTemplate jdbc,
                                     DispositivoInfoService dispositivoInfo,
                                     @Value("${cactus.pdv.sync.habilitado:false}") boolean habilitado,
                                     @Value("${cactus.pdv.sync.loja-id:}") Long lojaId,
                                     @Value("${cactus.pdv.sync.dispositivo-id:}") String dispositivoId,
                                     @Value("${cactus.pdv.sync.envio.a-partir-de:}") String aPartirDe,
                                     @Value("${cactus.pdv.sync.envio.tamanho-lote:100}") int tamanhoLote) {
        this.client = client;
        this.montador = montador;
        this.jdbc = jdbc;
        this.habilitado = habilitado;
        this.lojaId = lojaId;
        this.dispositivoBase = dispositivoId == null || dispositivoId.isBlank() ? dispositivoInfo.getHostname() : dispositivoId;
        this.aPartirDe = aPartirDe == null || aPartirDe.isBlank() ? null : LocalDate.parse(aPartirDe);
        this.tamanhoLote = tamanhoLote;
    }

    /**
     * Identificação deste PDV no ERP (máx. 30): o nome configurado (ou hostname) mais o sufixo do banco
     * ({@code SINCRONIZACAO_INSTALACAO}, criado pela migration). Os ids locais recomeçam num banco recriado;
     * sem o sufixo o ERP tomaria o registro novo por reenvio do antigo. Banco que já tinha envios antes
     * da V27 tem sufixo vazio e mantém o nome de sempre.
     */
    public String dispositivoId() {
        String resolvido = dispositivoResolvido;
        if (resolvido == null) {
            String sufixo = jdbc.queryForObject("SELECT SUFIXO FROM SINCRONIZACAO_INSTALACAO WHERE ID = 1", String.class);
            String marca = sufixo == null || sufixo.isEmpty() ? "" : "~" + sufixo;
            int limite = 30 - marca.length();
            resolvido = (dispositivoBase.length() <= limite ? dispositivoBase : dispositivoBase.substring(0, limite)) + marca;
            dispositivoResolvido = resolvido;
        }
        return resolvido;
    }

    @Scheduled(initialDelayString = "${cactus.pdv.sync.atraso-inicial-ms:60000}",
            fixedDelayString = "${cactus.pdv.sync.intervalo-envio-ms:60000}")
    public void executarAgendado() {
        if (!habilitado) return;
        motivoIndisponivel().ifPresentOrElse(
                motivo -> LOGGER.warn("Envio ao ERP habilitado mas não pode rodar: {}", motivo),
                this::executar);
    }

    /** Por que a sincronização não pode rodar agora, ou vazio se pode. */
    public java.util.Optional<String> motivoIndisponivel() {
        if (!habilitado) return java.util.Optional.of("Sincronização com o ERP desligada (cactus.pdv.sync.habilitado=false).");
        if (!client.configurado()) return java.util.Optional.of("URL do ERP ou client da loja não configurados (cactus.pdv.sync.*).");
        if (lojaId == null) return java.util.Optional.of("Loja não configurada (cactus.pdv.sync.loja-id).");
        if (aPartirDe == null) return java.util.Optional.of("Data inicial do envio não configurada (cactus.pdv.sync.envio.a-partir-de).");
        return java.util.Optional.empty();
    }

    /**
     * Uma rodada: coleta e envia. {@code synchronized}: a tela de sincronização pode
     * disparar na mão enquanto o agendamento roda — a segunda espera a primeira, em vez
     * de as duas pegarem os mesmos pendentes.
     */
    public synchronized void executar() {
        reabrirRejeitados();
        coletar();
        // esvazia a fila: enquanto algum tipo encher o lote há mais para sair (limite de rodadas contra laço eterno)
        for (int rodada = 0; rodada < MAXIMO_RODADAS && enviar(); rodada++) {
            LOGGER.debug("Envio ao ERP: fila ainda tem registros, nova rodada.");
        }
        conferirRetorno();
    }

    /**
     * Rejeitado por formato costuma ser cadastro do ERP que o gerente corrige depois: tenta de novo
     * (até {@value #TENTATIVAS_REJEITADO}), com intervalo, sem ninguém precisar clicar.
     */
    private void reabrirRejeitados() {
        int reabertos = jdbc.update("UPDATE SINCRONIZACAO_ENVIO SET STATUS = 'P' WHERE STATUS = 'R' AND TENTATIVAS < ? "
                        + "AND (DATA_TENTATIVA IS NULL OR DATA_TENTATIVA < ?)",
                TENTATIVAS_REJEITADO, Timestamp.valueOf(LocalDateTime.now().minusMinutes(INTERVALO_REJEITADO_MIN)));
        if (reabertos > 0) LOGGER.info("Envio ao ERP: {} registro(s) rejeitado(s) voltam para nova tentativa.", reabertos);
    }

    /**
     * O ERP aceita o envelope na hora e aplica depois; se o módulo de destino recusar (ex.: produto
     * sem cadastro), só ele sabe. Pergunta o que terminou em erro e marca aqui, para o painel mostrar.
     * Falha de rede não é problema: tenta de novo na próxima rodada.
     */
    void conferirRetorno() {
        try {
            JsonNode resposta = client.get("/api/v1/sync/retorno", Map.of("lojaId", lojaId, "dispositivoId", dispositivoId(), "status", "ERRO", "size", 500));
            java.util.Set<String> comErro = new java.util.HashSet<>();
            for (JsonNode r : resposta.path("conteudo")) {
                String idOrigem = r.path("idOrigem").asText();
                comErro.add(idOrigem);
                jdbc.update("UPDATE SINCRONIZACAO_ENVIO SET RESULTADO_ERP = 'X', MOTIVO_ERP = ? WHERE ID_ORIGEM = ? AND STATUS = 'E'",
                        truncar(r.path("motivoErro").asText("O ERP recusou na aplicação")), idOrigem);
            }
            // o que estava marcado e já não está na lista foi corrigido no ERP
            List<String> marcados = jdbc.queryForList("SELECT ID_ORIGEM FROM SINCRONIZACAO_ENVIO WHERE RESULTADO_ERP = 'X'", String.class);
            for (String idOrigem : marcados) {
                if (!comErro.contains(idOrigem)) {
                    jdbc.update("UPDATE SINCRONIZACAO_ENVIO SET RESULTADO_ERP = NULL, MOTIVO_ERP = NULL WHERE ID_ORIGEM = ?", idOrigem);
                }
            }
        } catch (RuntimeException ex) {
            LOGGER.warn("Retorno do ERP indisponível agora, confere na próxima rodada: {}", ex.getMessage());
        }
    }

    // ================================================================ coleta

    void coletar() {
        Date desde = Date.valueOf(aPartirDe);
        enfileirar("ABERTURA_CAIXA", "SELECT ID FROM PDV_MOVIMENTO WHERE DATA_ABERTURA >= ?", desde);
        enfileirar("SUPRIMENTO", "SELECT ID FROM PDV_SUPRIMENTO WHERE DATA_SUPRIMENTO >= ?", desde);
        enfileirar("SANGRIA", "SELECT ID FROM PDV_SANGRIA WHERE DATA_SANGRIA >= ?", desde);
        enfileirar("CONFERENCIA_CAIXA", "SELECT ID FROM PDV_CONFERENCIA_CAIXA WHERE DATA_CONFERENCIA >= ?", desde);
        // só turno já fechado (F) — fechamento temporário (T) ainda pode ser reaberto
        enfileirar("FECHAMENTO_CAIXA", "SELECT ID FROM PDV_MOVIMENTO WHERE STATUS_MOVIMENTO = 'F' AND DATA_FECHAMENTO >= ?", desde);
        enfileirar("LOG_ERRO_PDV", "SELECT ID FROM PDV_INCIDENTE WHERE DATA_HORA >= ?", desde);
        enfileirar("INTERVENCAO_PDV", "SELECT ID FROM PDV_INTERVENCAO WHERE DATA_SOLICITACAO >= ?", desde);
        enfileirar("FIADO_LANCAMENTO", "SELECT ID FROM CLIENTE_FIADO_LANCAMENTO WHERE DATA_LANCAMENTO >= ?", desde);
        enfileirar("ESTOQUE_MOVIMENTO", "SELECT ID FROM ESTOQUE_MOVIMENTO WHERE DATA_MOVIMENTO >= ?", desde);
        enfileirar("VENDA_PDV", "SELECT ID FROM PDV_VENDA_CABECALHO WHERE DATA_VENDA >= ? "
                + "AND (STATUS_VENDA IN ('F','P') OR (STATUS_VENDA = 'C' AND DATA_CANCELAMENTO IS NOT NULL))", desde);
        enfileirar("DEVOLUCAO_PDV", "SELECT d.ID FROM PDV_DEVOLUCAO d WHERE d.DATA_DEVOLUCAO >= ? AND EXISTS (SELECT 1 FROM "
                + "SINCRONIZACAO_ENVIO e WHERE e.TIPO_REGISTRO = 'VENDA_PDV' AND e.ID_LOCAL = d.ID_PDV_VENDA_CABECALHO)", desde);
        // ID_LOCAL do cancelamento = id da venda (uma venda só se cancela uma vez)
        enfileirar("CANCELAMENTO_VENDA_PDV", "SELECT v.ID FROM PDV_VENDA_CABECALHO v JOIN SINCRONIZACAO_ENVIO e "
                + "ON e.TIPO_REGISTRO = 'VENDA_PDV' AND e.ID_LOCAL = v.ID AND e.STATUS = 'E' AND e.SITUACAO_ENVIADA = 'F' "
                + "WHERE v.STATUS_VENDA = 'C' AND v.DATA_CANCELAMENTO IS NOT NULL AND v.DATA_VENDA >= ?", desde);
    }

    private void enfileirar(String tipo, String selectIds, Date desde) {
        String prefixo = dispositivoId() + ":" + PREFIXOS.get(tipo) + ":";
        int novos = jdbc.update("INSERT INTO SINCRONIZACAO_ENVIO (TIPO_REGISTRO, ID_LOCAL, ID_ORIGEM, STATUS, TENTATIVAS, DATA_CRIACAO) "
                        + "SELECT ?, o.ID, CONCAT(?, o.ID), 'P', 0, ? FROM (" + selectIds + ") o "
                        + "WHERE NOT EXISTS (SELECT 1 FROM SINCRONIZACAO_ENVIO x WHERE x.TIPO_REGISTRO = ? AND x.ID_LOCAL = o.ID)",
                tipo, prefixo, Timestamp.valueOf(LocalDateTime.now()), desde, tipo);
        if (novos > 0) LOGGER.info("Envio ao ERP: {} registro(s) {} enfileirado(s).", novos, tipo);
    }

    // ================================================================ envio

    /** Uma passada por tipo. {@code true} se algum tipo encheu o lote (pode haver mais) e a passada avançou. */
    boolean enviar() {
        boolean haMais = false;
        for (String tipo : PREFIXOS.keySet()) {
            List<Map<String, Object>> fila = jdbc.queryForList("SELECT ID, ID_LOCAL, ID_ORIGEM FROM SINCRONIZACAO_ENVIO "
                    + "WHERE TIPO_REGISTRO = ? AND STATUS = 'P' ORDER BY ID LIMIT ?", tipo, tamanhoLote);
            if (!fila.isEmpty() && enviarLote(tipo, fila) > 0 && fila.size() >= tamanhoLote) haMais = true;
        }
        // bloqueados são tentados uma vez por rodada (falta vínculo; pode ter chegado no pull)
        for (String tipo : PREFIXOS.keySet()) {
            List<Map<String, Object>> bloqueados = jdbc.queryForList("SELECT ID, ID_LOCAL, ID_ORIGEM FROM SINCRONIZACAO_ENVIO "
                    + "WHERE TIPO_REGISTRO = ? AND STATUS = 'B' ORDER BY ID LIMIT ?", tipo, tamanhoLote);
            if (!bloqueados.isEmpty()) enviarLote(tipo, bloqueados);
        }
        return haMais;
    }

    /** @return quantos registros saíram do pendente nesta chamada (aceitos, rejeitados, dispensados ou bloqueados). */
    private int enviarLote(String tipo, List<Map<String, Object>> fila) {
        int tratados = 0;
        List<Map<String, Object>> registros = new ArrayList<>();
        Map<String, Long> filaPorOrigem = new LinkedHashMap<>();
        Map<String, String> situacaoPorOrigem = new LinkedHashMap<>();
        for (Map<String, Object> linha : fila) {
            long idFila = ((Number) linha.get("ID")).longValue();
            long idLocal = ((Number) linha.get("ID_LOCAL")).longValue();
            String idOrigem = (String) linha.get("ID_ORIGEM");
            try {
                Map<String, Object> payload = montar(tipo, idLocal);
                if (payload == null) {
                    marcar(idFila, "D", "Dispensado: a venda foi enviada como cancelada.", null);
                    tratados++;
                    continue;
                }
                registros.add(Map.of("idOrigem", idOrigem, "payload", payload));
                filaPorOrigem.put(idOrigem, idFila);
                if ("VENDA_PDV".equals(tipo)) situacaoPorOrigem.put(idOrigem, (String) payload.get("situacao"));
            } catch (EnvioBloqueadoException ex) {
                marcar(idFila, "B", ex.getMessage(), null);
                tratados++;
            }
        }
        if (registros.isEmpty()) return tratados;

        Map<String, Object> lote = new LinkedHashMap<>();
        lote.put("lojaId", lojaId);
        lote.put("dispositivoId", dispositivoId());
        lote.put("tipoRegistro", tipo);
        lote.put("registros", registros);
        JsonNode resposta;
        try {
            resposta = client.post("/api/v1/sync/lotes", lote);
        } catch (RuntimeException ex) {
            LOGGER.warn("Envio de {} ao ERP falhou, fica pendente para a próxima rodada: {}", tipo, ex.getMessage());
            filaPorOrigem.values().forEach(id -> jdbc.update("UPDATE SINCRONIZACAO_ENVIO SET STATUS = 'P', TENTATIVAS = TENTATIVAS + 1, "
                    + "ULTIMO_ERRO = ? WHERE ID = ?", truncar(ex.getMessage()), id));
            return tratados;
        }
        int aceitos = 0;
        for (JsonNode r : resposta.path("resultados")) {
            Long idFila = filaPorOrigem.get(r.path("idOrigem").asText());
            if (idFila == null) continue;
            if ("ACEITO".equals(r.path("situacao").asText())) {
                marcar(idFila, "E", null, situacaoPorOrigem.get(r.path("idOrigem").asText()));
                aceitos++;
                tratados++;
            } else {
                marcar(idFila, "R", r.path("motivo").asText("Rejeitado pelo ERP"), null);
                tratados++;
            }
        }
        LOGGER.info("Envio ao ERP: lote de {} — {} aceito(s) de {}.", tipo, aceitos, registros.size());
        return tratados;
    }

    /** {@code null} = dispensado (devolução de venda que saiu cancelada). */
    private Map<String, Object> montar(String tipo, long idLocal) {
        return switch (tipo) {
            case "ABERTURA_CAIXA" -> montador.aberturaCaixa(idLocal);
            case "SUPRIMENTO" -> montador.suprimento(idLocal);
            case "SANGRIA" -> montador.sangria(idLocal);
            case "CONFERENCIA_CAIXA" -> montador.conferenciaCaixa(idLocal);
            case "FECHAMENTO_CAIXA" -> montador.fechamentoCaixa(idLocal);
            case "LOG_ERRO_PDV" -> montador.incidente(idLocal);
            case "INTERVENCAO_PDV" -> montador.intervencao(idLocal);
            case "FIADO_LANCAMENTO" -> montador.fiadoLancamento(idLocal);
            case "ESTOQUE_MOVIMENTO" -> montador.estoqueMovimento(idLocal);
            case "VENDA_PDV" -> montador.venda(idLocal);
            case "DEVOLUCAO_PDV" -> montarDevolucao(idLocal);
            case "CANCELAMENTO_VENDA_PDV" -> montador.cancelamentoVenda(idLocal, idOrigemVenda(idLocal));
            default -> throw new IllegalArgumentException("Tipo sem montador: " + tipo);
        };
    }

    private Map<String, Object> montarDevolucao(long devolucaoId) {
        Long vendaId = jdbc.queryForObject("SELECT ID_PDV_VENDA_CABECALHO FROM PDV_DEVOLUCAO WHERE ID = ?", Long.class, devolucaoId);
        List<Map<String, Object>> venda = jdbc.queryForList("SELECT STATUS, SITUACAO_ENVIADA FROM SINCRONIZACAO_ENVIO "
                + "WHERE TIPO_REGISTRO = 'VENDA_PDV' AND ID_LOCAL = ?", vendaId);
        if (venda.isEmpty() || !"E".equals(venda.get(0).get("STATUS"))) {
            throw new EnvioBloqueadoException("Aguardando a venda #" + vendaId + " ser aceita pelo ERP.");
        }
        if ("C".equals(venda.get(0).get("SITUACAO_ENVIADA"))) return null;
        return montador.devolucao(devolucaoId, idOrigemVenda(vendaId));
    }

    private String idOrigemVenda(long vendaId) {
        // o que foi de fato enviado (o nome do dispositivo pode ter mudado desde então)
        return jdbc.queryForObject("SELECT ID_ORIGEM FROM SINCRONIZACAO_ENVIO WHERE TIPO_REGISTRO = 'VENDA_PDV' AND ID_LOCAL = ?",
                String.class, vendaId);
    }

    private void marcar(long idFila, String status, String erro, String situacaoEnviada) {
        jdbc.update("UPDATE SINCRONIZACAO_ENVIO SET STATUS = ?, ULTIMO_ERRO = ?, SITUACAO_ENVIADA = COALESCE(?, SITUACAO_ENVIADA), "
                        + "TENTATIVAS = TENTATIVAS + 1, DATA_TENTATIVA = ?, DATA_ENVIO = CASE WHEN ? = 'E' THEN ? ELSE DATA_ENVIO END WHERE ID = ?",
                status, truncar(erro), situacaoEnviada, Timestamp.valueOf(LocalDateTime.now()), status, Timestamp.valueOf(LocalDateTime.now()), idFila);
    }

    private static String truncar(String texto) {
        return texto == null ? null : texto.length() <= 500 ? texto : texto.substring(0, 500);
    }
}
