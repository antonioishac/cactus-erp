package br.com.cactusdigital.erp.mobile.coletor;

import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import br.com.cactusdigital.erp.mobile.dto.SincronizarAlertasRequest;
import br.com.cactusdigital.erp.mobile.dto.SincronizarAlertasRequest.ItemAlerta;
import br.com.cactusdigital.erp.mobile.repository.AlertaHistoricoRepository;
import br.com.cactusdigital.erp.mobile.repository.PushAssinaturaRepository;
import br.com.cactusdigital.erp.mobile.service.AlertaHistoricoService;
import br.com.cactusdigital.erp.mobile.service.AvisoMargemEmail;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Forma os alertas graves no servidor, para o push funcionar com o ERP fechado. Tipos, chaves e títulos são os
 * mesmos de {@code alertas.ts}/{@code historicoModelo.ts} do web: a chave única do histórico é o que evita duplicar.
 * Só atende empresas que já têm aparelho inscrito ou histórico.
 */
@Component
@ConditionalOnProperty(name = "cactus.mobile.coletor.habilitado", havingValue = "true")
public class ColetorAlertas {

    private static final Logger log = LoggerFactory.getLogger(ColetorAlertas.class);
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Só o que pede ação agora vira aviso: vencido ou a vencer na semana. */
    static final int DIAS_VALIDADE = 7;
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM HH:mm");
    /** Mesmos rótulos de {@code TIPO_REGISTRO_LABEL} do web (entram na chave do alerta). */
    private static final Map<String, String> TIPOS_PDV = Map.ofEntries(
            Map.entry("ESTOQUE_MOVIMENTO", "Movimento de estoque"), Map.entry("SANGRIA", "Sangria"),
            Map.entry("SUPRIMENTO", "Suprimento"), Map.entry("ABERTURA_CAIXA", "Abertura de caixa"),
            Map.entry("FECHAMENTO_CAIXA", "Fechamento de caixa"), Map.entry("LOG_ERRO_PDV", "Incidente do PDV"),
            Map.entry("INTERVENCAO_PDV", "Liberação do autoatendimento"),
            Map.entry("CONFERENCIA_CAIXA", "Conferência de caixa"), Map.entry("FIADO_LANCAMENTO", "Fiado"),
            Map.entry("VENDA_PDV", "Venda"), Map.entry("DEVOLUCAO_PDV", "Devolução"));

    private final FontesErp fontes;
    private final AlertaHistoricoService historico;
    private final AlertaHistoricoRepository alertas;
    private final PushAssinaturaRepository assinaturas;
    private final ZoneId fuso;
    private final AvisoMargemEmail email;

    public ColetorAlertas(FontesErp fontes, AlertaHistoricoService historico, AlertaHistoricoRepository alertas,
            PushAssinaturaRepository assinaturas, @Value("${cactus.mobile.coletor.fuso:America/Sao_Paulo}") ZoneId fuso,
            AvisoMargemEmail email) {
        this.fontes = fontes;
        this.historico = historico;
        this.alertas = alertas;
        this.assinaturas = assinaturas;
        this.fuso = fuso;
        this.email = email;
    }

    @Scheduled(fixedDelayString = "${cactus.mobile.coletor.intervalo:PT5M}", initialDelayString = "PT1M")
    @TarefaUnica("mobile-coletor-alertas")
    public void coletar() {
        var empresas = new TreeSet<>(assinaturas.empresas());
        empresas.addAll(alertas.empresas());
        for (Long empresaId : empresas) {
            try {
                coletar(empresaId);
            } catch (RuntimeException e) {
                log.warn("Coletor de alertas falhou na empresa {}: {}", empresaId, e.getMessage());
            }
        }
    }

    /** Separado e diário: a margem custa chamadas ao cadastro e ao estoque por ficha. */
    @Scheduled(cron = "${cactus.mobile.coletor.margem-cron:0 30 7 * * *}", zone = "${cactus.mobile.coletor.fuso:America/Sao_Paulo}")
    @TarefaUnica("mobile-coletor-margem")
    public void coletarMargem() {
        var empresas = new TreeSet<>(assinaturas.empresas());
        empresas.addAll(alertas.empresas());
        for (Long empresaId : empresas) {
            try {
                fonte(empresaId, "produção", () -> margens(empresaId), itens -> {
                    var resultado = historico.sincronizar(empresaId, null,
                            new SincronizarAlertasRequest(List.of("margem-baixa"), itens.stream().limit(500).toList()));
                    // e-mail só quando surge algo (novo ou reaberto), depois de gravado
                    if (resultado.novos() + resultado.reabertos() > 0) {
                        email.avisar(empresaId, itens.stream().map(ItemAlerta::titulo).toList());
                    }
                });
            } catch (RuntimeException e) {
                log.warn("Coletor de margem falhou na empresa {}: {}", empresaId, e.getMessage());
            }
        }
    }

    /** Sem valores: o histórico é visto por quem não tem permissão de custo. */
    private List<ItemAlerta> margens(Long empresaId) {
        List<ItemAlerta> itens = new ArrayList<>();
        for (FontesErp.Perfil perfil : fontes.perfisPreco(empresaId)) {
            if (!"ATIVO".equals(perfil.situacao())) {
                continue;
            }
            var alerta = fontes.margens(perfil.id());
            // nada calculado (estoque ou cadastro fora do ar): não dar como resolvido o que já existe
            if (alerta.avaliadas() == 0 && alerta.naoAvaliadas() > 0) {
                throw new IllegalStateException("nenhuma ficha avaliada no perfil " + perfil.id());
            }
            alerta.itens().forEach(m -> itens.add(new ItemAlerta("margem-baixa", m.fichaId() + "|" + perfil.id(),
                    cortar(m.descricao() + " · " + perfil.nome(), 200), "Margem abaixo do alvo do perfil de preço", true)));
        }
        return itens;
    }

    private void coletar(Long empresaId) {
        LocalDate hoje = LocalDate.now(fuso);
        List<String> avaliados = new ArrayList<>();
        List<ItemAlerta> itens = new ArrayList<>();

        fonte(empresaId, "fiscal", () -> fontes.notasRejeitadas(empresaId), notas -> {
            avaliados.add("nfe-rejeitada");
            notas.stream()
                    .filter(n -> n.dataEmissao() == null
                            || !LocalDate.parse(n.dataEmissao().substring(0, 10)).isBefore(hoje.minusDays(7)))
                    .forEach(n -> itens.add(item("nfe-rejeitada",
                            n.numero() != null ? "NF-e nº " + n.numero() : "Venda #" + n.vendaId(), n.id(), n.mensagemSefaz())));
        });
        fonte(empresaId, "financeiro", () -> fontes.pagarAte(empresaId, hoje), titulos -> {
            avaliados.add("pagar-vencidos");
            avaliados.add("pagar-hoje");
            titulos.forEach(t -> itens.add(item(t.dataVencimento().isBefore(hoje) ? "pagar-vencidos" : "pagar-hoje",
                    t.descricao() != null ? t.descricao()
                            : t.numeroDocumento() != null ? t.numeroDocumento() : "Título #" + t.tituloId(),
                    t.tituloId(), "Vence " + DATA.format(t.dataVencimento()) + " · " + reais(t.valorSaldo()))));
        });
        fonte(empresaId, "estoque", () -> fontes.reposicao(empresaId), produtos -> {
            avaliados.add("reposicao");
            produtos.stream()
                    .filter(r -> "REPOR_AGORA".equals(r.urgencia()))
                    .forEach(r -> itens.add(item("reposicao", r.produtoNome(), r.produtoId(),
                            "Dura " + r.diasCobertura() + " dia(s)")));
        });

        fonte(empresaId, "validade", () -> fontes.lotesVencendo(empresaId, DIAS_VALIDADE), lotes -> {
            avaliados.add("validade-lote");
            lotes.forEach(l -> itens.add(new ItemAlerta("validade-lote", l.loteId() + "|" + l.depositoId(),
                    cortar(l.produtoNome() + " · lote " + l.codigo(), 200),
                    cortar((l.diasParaVencer() < 0 ? "Venceu em " : "Vence em ") + DATA.format(l.dataValidade())
                            + " · " + l.depositoNome(), 500), true)));
        });

        fonte(empresaId, "sincronização", () -> fontes.registrosPdv(empresaId, "ERRO", "desc"), registros -> {
            avaliados.add("sync-erro");
            registros.forEach(r -> itens.add(itemPdv("sync-erro", empresaId, r)));
        });
        Instant limite = Instant.now().minus(Duration.ofHours(1));
        fonte(empresaId, "sincronização", () -> fontes.registrosPdv(empresaId, "RECEBIDO", "asc"), registros -> {
            avaliados.add("sync-parada");
            registros.stream()
                    .filter(r -> !r.dataCriacao().isAfter(limite))
                    .forEach(r -> itens.add(itemPdv("sync-parada", empresaId, r)));
        });

        if (!avaliados.isEmpty()) {
            historico.sincronizar(empresaId, null,
                    new SincronizarAlertasRequest(avaliados, itens.stream().limit(500).toList()));
        }
    }

    /** Fonte fora do ar não entra nos tipos avaliados, então nada dela é dado como resolvido. */
    private static <T> void fonte(Long empresaId, String nome, Supplier<T> consulta, Consumer<T> uso) {
        T dados;
        try {
            dados = consulta.get();
        } catch (RuntimeException e) {
            log.warn("Coletor: {} indisponível para a empresa {}: {}", nome, empresaId, e.getMessage());
            return;
        }
        uso.accept(dados);
    }

    private ItemAlerta itemPdv(String tipo, Long empresaId, FontesErp.RegistroPdv r) {
        String detalhe = r.motivoErro() != null ? r.motivoErro()
                : "Recebido " + DATA_HORA.withZone(fuso).format(r.dataCriacao());
        return item(tipo, TIPOS_PDV.getOrDefault(r.tipoRegistro(), r.tipoRegistro()) + " · loja " + empresaId, r.id(),
                detalhe + " · " + r.dispositivoId());
    }

    private static ItemAlerta item(String tipo, String titulo, Long id, String detalhe) {
        String nome = titulo == null ? "#" + id : titulo;
        return new ItemAlerta(tipo, cortar(nome + "|" + id, 120), cortar(nome, 200),
                detalhe == null ? null : cortar(detalhe, 500), true);
    }

    private static String cortar(String texto, int max) {
        return texto.length() <= max ? texto : texto.substring(0, max);
    }

    private static String reais(BigDecimal valor) {
        return NumberFormat.getCurrencyInstance(Locale.of("pt", "BR")).format(valor);
    }
}
