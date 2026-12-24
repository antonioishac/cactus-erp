package br.com.cactusdigital.erp.mobile.coletor;

import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import br.com.cactusdigital.erp.mobile.dto.SincronizarAlertasRequest;
import br.com.cactusdigital.erp.mobile.dto.SincronizarAlertasRequest.ItemAlerta;
import br.com.cactusdigital.erp.mobile.repository.AlertaHistoricoRepository;
import br.com.cactusdigital.erp.mobile.repository.PushAssinaturaRepository;
import br.com.cactusdigital.erp.mobile.service.AlertaHistoricoService;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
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

    private final FontesErp fontes;
    private final AlertaHistoricoService historico;
    private final AlertaHistoricoRepository alertas;
    private final PushAssinaturaRepository assinaturas;
    private final ZoneId fuso;

    public ColetorAlertas(FontesErp fontes, AlertaHistoricoService historico, AlertaHistoricoRepository alertas,
            PushAssinaturaRepository assinaturas, @Value("${cactus.mobile.coletor.fuso:America/Sao_Paulo}") ZoneId fuso) {
        this.fontes = fontes;
        this.historico = historico;
        this.alertas = alertas;
        this.assinaturas = assinaturas;
        this.fuso = fuso;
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
