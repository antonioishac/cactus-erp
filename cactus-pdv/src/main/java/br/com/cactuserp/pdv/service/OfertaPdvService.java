package br.com.cactuserp.pdv.service;

import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.PdvVendaDetalhe;
import br.com.cactuserp.pdv.entity.TipoOperacaoDescontoAcrescimo;
import br.com.cactuserp.pdv.entity.TipoEntradaValor;
import br.com.cactuserp.pdv.entity.PdvOperador;
import br.com.cactuserp.pdv.entity.SimNao;
import br.com.cactuserp.pdv.repository.PdvVendaDetalheRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Combos e leve X pague Y, cadastrados na loja/delivery (mesma regra: o de maior desconto leva o item primeiro).
 * O PDV guarda uma cópia em {@code OFERTA_CATALOGO} para funcionar sem o ERP.
 */
@Service
public class OfertaPdvService {

    private static final Logger LOGGER = LoggerFactory.getLogger(OfertaPdvService.class);

    /** {@code itens}: quantidade por id do produto no ERP. */
    public record Oferta(String nome, String tipo, List<Integer> dias, LocalTime horaInicio, LocalTime horaFim,
                         LocalDate dataInicio, LocalDate dataFim, BigDecimal precoCombo, int pague,
                         Map<Long, Integer> itens) {

        /** Janela que vira a noite conta no dia em que começou. */
        boolean vigente(LocalDateTime agora) {
            LocalTime hora = agora.toLocalTime();
            LocalDate dia = agora.toLocalDate();
            if (horaInicio != null && horaFim != null) {
                if (horaFim.isAfter(horaInicio)) {
                    if (hora.isBefore(horaInicio) || !hora.isBefore(horaFim)) return false;
                } else if (hora.isBefore(horaFim)) {
                    dia = dia.minusDays(1);
                } else if (hora.isBefore(horaInicio)) {
                    return false;
                }
            }
            return (dataInicio == null || !dia.isBefore(dataInicio)) && (dataFim == null || !dia.isAfter(dataFim))
                    && (dias.isEmpty() || dias.contains(dia.getDayOfWeek().getValue()));
        }
    }

    public record Linha(long id, long produtoErpId, BigDecimal quantidade, BigDecimal valorUnitario) {
        BigDecimal bruto() {
            return valorUnitario.multiply(quantidade);
        }
    }

    private final ErpSincronizacaoClient erp;
    private final JdbcTemplate jdbc;
    private final PdvVendaDetalheRepository detalheRepository;
    private final DescontoAcrescimoService descontoService;
    private final Long filialId;
    private final ObjectMapper json = new ObjectMapper();

    public OfertaPdvService(ErpSincronizacaoClient erp, JdbcTemplate jdbc, PdvVendaDetalheRepository detalheRepository,
                            DescontoAcrescimoService descontoService,
                            @Value("${cactus.pdv.sync.loja-id:}") String filialId) {
        this.erp = erp;
        this.jdbc = jdbc;
        this.detalheRepository = detalheRepository;
        this.descontoService = descontoService;
        this.filialId = filialId == null || filialId.isBlank() ? null : Long.valueOf(filialId.trim());
    }

    /** Sem travar a tela; se o ERP falhar, a cópia local fica. */
    public void atualizarEmSegundoPlano() {
        if (filialId == null || !erp.configurado()) return;
        CompletableFuture.runAsync(this::atualizar).exceptionally(e -> {
            LOGGER.warn("Ofertas não atualizadas: {}", e.getMessage());
            return null;
        });
    }

    private void atualizar() {
        JsonNode lista = erp.get("/api/v1/sync/ofertas-loja", Map.of("lojaId", filialId));
        if (!lista.isArray()) {
            throw new IllegalStateException("Resposta de ofertas inválida");
        }
        jdbc.update("DELETE FROM OFERTA_CATALOGO");
        for (JsonNode o : lista) {
            jdbc.update("REPLACE INTO OFERTA_CATALOGO (ID, DADOS) VALUES (?, ?)", o.path("id").asLong(), o.toString());
        }
    }

    Oferta ler(String texto) {
        try {
            JsonNode o = json.readTree(texto);
            List<Integer> dias = new ArrayList<>();
            o.path("diasSemana").forEach(d -> dias.add(d.asInt()));
            Map<Long, Integer> itens = new LinkedHashMap<>();
            o.path("itens").forEach(i -> itens.merge(i.path("produtoErpId").asLong(), i.path("quantidade").asInt(), Integer::sum));
            return new Oferta(o.path("nome").asText(), o.path("tipo").asText(), dias,
                    o.hasNonNull("horaInicio") ? LocalTime.parse(o.get("horaInicio").asText()) : null,
                    o.hasNonNull("horaFim") ? LocalTime.parse(o.get("horaFim").asText()) : null,
                    o.hasNonNull("dataInicio") ? LocalDate.parse(o.get("dataInicio").asText()) : null,
                    o.hasNonNull("dataFim") ? LocalDate.parse(o.get("dataFim").asText()) : null,
                    o.hasNonNull("precoCombo") ? new BigDecimal(o.get("precoCombo").asText()) : null,
                    o.path("pagueQuantidade").asInt(), itens);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Oferta gravada inválida", e);
        }
    }

    /** Tira o desconto de oferta do cupom (antes de mexer nos itens). */
    @Transactional
    public void retirar(PdvVendaCabecalho cupom) {
        descontoService.aplicarOfertas(cupom, Map.of());
    }

    /**
     * Recalcula as ofertas do cupom. Linha de orçamento (preço aprovado) ou com desconto/acréscimo do operador na
     * própria linha não participa.
     */
    @Transactional
    public void aplicar(PdvVendaCabecalho cupom) {
        LocalDateTime agora = LocalDateTime.now();
        List<Oferta> ofertas = jdbc.queryForList("SELECT DADOS FROM OFERTA_CATALOGO ORDER BY ID", String.class)
                .stream().map(this::ler).filter(o -> o.vigente(agora)).toList();
        List<Linha> linhas = new ArrayList<>();
        if (!ofertas.isEmpty()) {
            for (PdvVendaDetalhe d : detalheRepository.buscarDetalhesComProduto(cupom)) {
                if (d.getCancelado() == SimNao.S || d.getProduto() == null
                        || positivo(d.getValorDescontoItem()) || positivo(d.getValorAcrescimoItem())) continue;
                List<Long> idErp = jdbc.queryForList("SELECT ID_ERP FROM PRODUTO WHERE ID = ?", Long.class,
                        d.getProduto().getId());
                if (idErp.isEmpty() || idErp.get(0) == null) continue;
                Linha linha = linhaDe(d, idErp.get(0));
                if (linha != null) linhas.add(linha);
            }
        }
        Map<Long, String> nomes = new HashMap<>();
        Map<Long, BigDecimal> descontos = calcular(ofertas, linhas, nomes);
        descontoService.aplicarOfertas(cupom, descontos, nomes);
    }

    /** Desconto/acréscimo do operador na linha: ela sai da oferta e o resto do cupom é recalculado. */
    @Transactional
    public PdvVendaDetalhe aplicarAjusteNoItem(PdvVendaDetalhe item,
            TipoOperacaoDescontoAcrescimo tipo, BigDecimal valor, TipoEntradaValor tipoEntrada,
            PdvOperador autorizador) {
        PdvVendaDetalhe atualizado = descontoService.aplicarEmItem(item, tipo, valor, tipoEntrada, autorizador);
        // o cabeçalho do item recebido está fora da sessão; o do atualizado pertence a esta transação
        aplicar(atualizado.getPdvVendaCabecalho());
        return atualizado;
    }

    /** Só o preço base entra na oferta, nunca os adicionais; nulo para linha de orçamento ou de conta. */
    static Linha linhaDe(PdvVendaDetalhe d, long produtoErpId) {
        // a conta já foi apresentada (e pode estar parcialmente paga): o total dela não muda
        if (d.getContaAbertaItem() != null
                || d.getTextoOpcoes() != null && d.getTextoOpcoes().startsWith(OrcamentoErpService.TEXTO_ITEM)) return null;
        BigDecimal opcoes = d.getValorOpcoes() == null ? BigDecimal.ZERO : d.getValorOpcoes();
        return new Linha(d.getId() == null ? 0 : d.getId(), produtoErpId, d.getQuantidade(),
                d.getValorUnitario().subtract(opcoes));
    }

    private static boolean positivo(BigDecimal v) {
        return v != null && v.signum() > 0;
    }

    /** Desconto por linha (id), já filtradas as ofertas vigentes. */
    static Map<Long, BigDecimal> calcular(List<Oferta> ofertas, List<Linha> linhas) {
        return calcular(ofertas, linhas, new HashMap<>());
    }

    /** {@code nomes} recebe, por linha com desconto, o nome das ofertas que a alcançaram. */
    static Map<Long, BigDecimal> calcular(List<Oferta> ofertas, List<Linha> linhas, Map<Long, String> nomes) {
        Map<Long, List<Linha>> porProduto = new LinkedHashMap<>();
        linhas.forEach(l -> porProduto.computeIfAbsent(l.produtoErpId(), k -> new ArrayList<>()).add(l));
        Map<Long, BigDecimal> restante = new HashMap<>();
        Map<Long, BigDecimal> precos = new HashMap<>();
        porProduto.forEach((produto, grupo) -> {
            BigDecimal qtd = grupo.stream().map(Linha::quantidade).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal valor = grupo.stream().map(Linha::bruto).reduce(BigDecimal.ZERO, BigDecimal::add);
            restante.put(produto, qtd);
            precos.put(produto, qtd.signum() == 0 ? BigDecimal.ZERO : valor.divide(qtd, 6, RoundingMode.HALF_UP));
        });
        record Candidata(Oferta oferta, BigDecimal ganho) {
        }
        List<Candidata> candidatas = ofertas.stream()
                .filter(o -> !o.itens().isEmpty() && o.itens().keySet().stream().allMatch(precos::containsKey))
                .map(o -> {
                    if ("LEVE_PAGUE".equals(o.tipo())) {
                        var item = o.itens().entrySet().iterator().next();
                        int gratis = o.pague() > 0 ? item.getValue() - o.pague() : 0;
                        return new Candidata(o, precos.get(item.getKey()).multiply(BigDecimal.valueOf(gratis)));
                    }
                    BigDecimal cheio = o.itens().entrySet().stream()
                            .map(i -> precos.get(i.getKey()).multiply(BigDecimal.valueOf(i.getValue())))
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    return new Candidata(o, o.precoCombo() == null ? BigDecimal.ZERO : cheio.subtract(o.precoCombo()));
                })
                .filter(c -> c.ganho().signum() > 0)
                .sorted(Comparator.comparing(Candidata::ganho).reversed())
                .toList();
        Map<Long, BigDecimal> porProdutoDesconto = new LinkedHashMap<>();
        Map<Long, String> nomesPorProduto = new HashMap<>();
        for (Candidata c : candidatas) {
            var itens = c.oferta().itens();
            int vezes = itens.entrySet().stream()
                    .mapToInt(i -> restante.get(i.getKey()).divideToIntegralValue(BigDecimal.valueOf(i.getValue())).intValue())
                    .min().orElse(0);
            if (vezes <= 0) continue;
            itens.keySet().forEach(produto -> nomesPorProduto.merge(produto, c.oferta().nome(), (a, b) -> a + " + " + b));
            Map<Long, BigDecimal> pesos = new LinkedHashMap<>();
            itens.forEach((produto, qtd) -> {
                restante.merge(produto, BigDecimal.valueOf((long) qtd * vezes).negate(), BigDecimal::add);
                pesos.put(produto, precos.get(produto).multiply(BigDecimal.valueOf(qtd)));
            });
            ratear(c.ganho().multiply(BigDecimal.valueOf(vezes)), pesos)
                    .forEach((produto, v) -> porProdutoDesconto.merge(produto, v, BigDecimal::add));
        }
        Map<Long, BigDecimal> resultado = new LinkedHashMap<>();
        porProdutoDesconto.forEach((produto, desconto) -> {
            Map<Long, BigDecimal> pesos = new LinkedHashMap<>();
            porProduto.get(produto).forEach(l -> pesos.put(l.id(), l.bruto()));
            resultado.putAll(ratear(desconto, pesos));
            String nome = nomesPorProduto.get(produto);
            pesos.keySet().forEach(linha -> nomes.put(linha,
                    nome.length() > 150 ? nome.substring(0, 150) : nome));
        });
        return resultado;
    }

    /** Proporcional ao peso, em centavos; a última parte absorve o arredondamento. */
    private static Map<Long, BigDecimal> ratear(BigDecimal total, Map<Long, BigDecimal> pesos) {
        BigDecimal resto = total.setScale(2, RoundingMode.HALF_UP);
        BigDecimal soma = pesos.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<Long, BigDecimal> partes = new LinkedHashMap<>();
        int i = 0;
        for (var peso : pesos.entrySet()) {
            BigDecimal parte = ++i == pesos.size() ? resto
                    : total.multiply(peso.getValue()).divide(soma, 2, RoundingMode.HALF_UP).min(resto);
            partes.put(peso.getKey(), parte);
            resto = resto.subtract(parte);
        }
        return partes;
    }
}
