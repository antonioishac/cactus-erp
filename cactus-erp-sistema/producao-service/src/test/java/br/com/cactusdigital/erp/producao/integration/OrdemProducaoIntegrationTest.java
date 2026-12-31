package br.com.cactusdigital.erp.producao.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.cactusdigital.erp.producao.client.CustoEstoque;
import br.com.cactusdigital.erp.producao.client.EstoqueMovimentos;
import br.com.cactusdigital.erp.producao.client.ProdutoCatalogo;
import br.com.cactusdigital.erp.producao.client.ProdutoInfo;
import br.com.cactusdigital.erp.producao.exception.ProducaoErrorCode;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

/** 10 un = 2 kg do insumo 601 (custo 5) + 1 kg do insumo 602 (custo 4): previsto 1,40 por unidade. */
class OrdemProducaoIntegrationTest extends BaseIntegrationTest {

    @MockitoBean ProdutoCatalogo catalogo;
    @MockitoBean CustoEstoque custoEstoque;
    @MockitoBean EstoqueMovimentos estoque;
    @MockitoBean br.com.cactusdigital.erp.producao.client.Contabilidade contabilidade;
    @org.springframework.beans.factory.annotation.Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    /** Estoque de mentira, idempotente por origem como o real. */
    private final Map<String, EstoqueMovimentos.Lancamento> razao = new LinkedHashMap<>();
    private final List<String> falhas = new ArrayList<>();

    @BeforeEach
    void dublar() {
        when(catalogo.buscar(anyLong())).thenAnswer(c -> new ProdutoInfo(c.getArgument(0), "P", "Produto", "KG", null, null, null));
        when(custoEstoque.custosMedios(anyLong(), any())).thenReturn(Map.of(601L, new BigDecimal("5"), 602L, new BigDecimal("4")));
        when(estoque.empresaDoDeposito(anyLong())).thenReturn(30L);
        when(estoque.lancar(any())).thenAnswer(c -> {
            EstoqueMovimentos.Lancamento l = c.getArgument(0);
            String chave = l.origemTipo() + ":" + l.origemId();
            if (!razao.containsKey(chave)) {
                String falha = l.origemTipo() + ":" + l.produtoId();
                if (falhas.contains("recusa " + falha)) {
                    throw new BusinessException(ProducaoErrorCode.ESTOQUE_RECUSOU, "Saldo insuficiente");
                }
                if (falhas.contains("queda " + falha)) {
                    throw new BusinessException(ProducaoErrorCode.INTEGRACAO_INDISPONIVEL);
                }
                razao.put(chave, l);
            }
            BigDecimal custo = l.custoUnitario() != null ? l.custoUnitario() : BigDecimal.valueOf(l.produtoId() == 601 ? 5 : 4);
            return new EstoqueMovimentos.Movimento(1L, custo);
        });
    }

    private ResultActions enviar(String url, String corpo) throws Exception {
        return mvc.perform(post(url).with(com("PRODUCAO_GERENCIAR", "CUSTO_CONSULTAR")).contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private static String id(ResultActions resposta) throws Exception {
        return String.valueOf((Object) com.jayway.jsonpath.JsonPath.read(
                resposta.andReturn().getResponse().getContentAsString(), "$.id"));
    }

    private BigDecimal saldo(long produto) {
        return razao.values().stream().filter(l -> l.produtoId() == produto)
                .map(l -> l.tipoMovimento().equals("ENTRADA") ? l.quantidade() : l.quantidade().negate())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    void coprodutoLevaParteDoCustoEOEstornoDesfaz() throws Exception {
        String ficha = id(enviar("/api/v1/fichas", """
                {"empresaId":30,"produtoId":900,"descricao":"Co","tipo":"PRODUCAO","rendimento":10,"itens":[
                 {"produtoId":601,"quantidade":2,"unidade":"KG"}]}
                """).andExpect(status().isCreated()));
        String ordem = "/api/v1/ordens/" + id(enviar("/api/v1/ordens",
                "{\"fichaId\":%s,\"quantidade\":10,\"depositoInsumoId\":1,\"depositoAcabadoId\":2}".formatted(ficha)));
        when(estoque.disponivel(601L, 1L)).thenReturn(new BigDecimal("0.5"));
        mvc.perform(get(ordem + "/disponibilidade").with(com("PRODUCAO_CONSULTAR")))
                .andExpect(jsonPath("$[0].falta").value(1.5));
        enviar(ordem + "/liberar", "").andExpect(status().isOk());
        String corpo = "{\"chave\":\"c%s\",\"quantidadeBoa\":10,\"coprodutos\":[{\"produtoId\":901,\"quantidade\":2,\"percentualCusto\":%s}]}";
        enviar(ordem + "/apontamentos", corpo.formatted("0", "100")).andExpect(status().isUnprocessableEntity());
        String apontamento = id(enviar(ordem + "/apontamentos", corpo.formatted("1", "20"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.coprodutos[0].custoUnitario").value(1.0)));
        assertThat(razao.values().stream().filter(l -> l.produtoId() == 900).findFirst().orElseThrow().custoUnitario())
                .isEqualByComparingTo("0.8");
        enviar(ordem + "/apontamentos/" + apontamento + "/estornar", "").andExpect(jsonPath("$.situacao").value("ESTORNADO"));
        assertThat(saldo(901)).isEqualByComparingTo("0");
        assertThat(saldo(900)).isEqualByComparingTo("0");
        enviar(ordem + "/cancelar", "").andExpect(status().isOk()); // o banco é dos outros testes também
    }

    @Test
    void previaDoBlocoKSomaProducaoEConsumoDoPeriodo() throws Exception {
        String ficha = id(enviar("/api/v1/fichas", """
                {"empresaId":30,"produtoId":800,"descricao":"K","tipo":"PRODUCAO","rendimento":10,"itens":[
                 {"produtoId":801,"quantidade":2,"unidade":"KG"}]}
                """).andExpect(status().isCreated()));
        String numero = id(enviar("/api/v1/ordens",
                "{\"fichaId\":%s,\"quantidade\":20,\"depositoInsumoId\":1,\"depositoAcabadoId\":2}".formatted(ficha)));
        enviar("/api/v1/ordens/" + numero + "/liberar", "").andExpect(status().isOk());
        enviar("/api/v1/ordens/" + numero + "/apontamentos", "{\"chave\":\"k1\",\"quantidadeBoa\":5}");
        enviar("/api/v1/ordens/" + numero + "/apontamentos", "{\"chave\":\"k2\",\"quantidadeBoa\":5}");
        var hoje = java.time.LocalDate.now(java.time.ZoneId.of("America/Sao_Paulo"));
        String url = "/api/v1/bloco-k?empresaId=30&de=%s&ate=%s";

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(url.formatted(hoje, hoje))
                        .with(com("PRODUCAO_CONSULTAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.k230[?(@.ordemId==" + numero + ")].quantidade").value(10.0))
                .andExpect(jsonPath("$.k235[?(@.ordemId==" + numero + ")].quantidade").value(2.0));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get(url.formatted(hoje.minusDays(40), hoje)).with(com("PRODUCAO_CONSULTAR")))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void apontaParcialReprocessaCompensaEEstorna() throws Exception {
        String ficha = id(enviar("/api/v1/fichas", """
                {"empresaId":30,"produtoId":600,"descricao":"OP","tipo":"PRODUCAO","rendimento":10,"itens":[
                 {"produtoId":601,"quantidade":2,"unidade":"KG"},{"produtoId":602,"quantidade":1,"unidade":"KG"}]}
                """).andExpect(status().isCreated()));
        String ordem = "/api/v1/ordens/" + id(enviar("/api/v1/ordens",
                "{\"fichaId\":%s,\"quantidade\":20,\"depositoInsumoId\":1,\"depositoAcabadoId\":2}".formatted(ficha))
                .andExpect(status().isCreated()));
        String parcial = "{\"chave\":\"a\",\"quantidadeBoa\":8,\"quantidadeRefugo\":2,\"motivoRefugo\":\"queimou\",\"validade\":\"2030-01-31\"}";
        when(estoque.lote(anyLong(), any(), any(), any())).thenReturn(77L);
        when(estoque.lotesDaBaixa(anyLong(), anyLong(), any(), anyLong())).thenReturn(List.of(
                new EstoqueMovimentos.LoteBaixado("F1", java.time.LocalDate.of(2030, 1, 5), new BigDecimal("2.000000"))));

        enviar(ordem + "/apontamentos", parcial).andExpect(status().isUnprocessableEntity()); // ainda planejada
        enviar(ordem + "/liberar", "").andExpect(status().isOk())
                .andExpect(jsonPath("$.materiais[0].empenhado").value(4.0));

        enviar(ordem + "/apontamentos", parcial).andExpect(status().isCreated())
                .andExpect(jsonPath("$.situacao").value("CONCLUIDO"))
                .andExpect(jsonPath("$.custoMaterial").value(14.0))
                .andExpect(jsonPath("$.lote").value(org.hamcrest.Matchers.startsWith("OP")))
                .andExpect(jsonPath("$.consumos[0].lotes").value("F1 val. 05/01/2030 (2)"));
        assertThat(razao.values().stream().filter(l -> "PRODUCAO_ENTRADA".equals(l.origemTipo())).findFirst().orElseThrow()
                .loteId()).isEqualTo(77L);
        org.mockito.Mockito.verify(contabilidade, org.mockito.Mockito.times(2)).contabilizar(any()); // consumo e entrada
        enviar(ordem + "/apontamentos", parcial).andExpect(status().isCreated()); // mesma chave não baixa de novo
        assertThat(saldo(601)).isEqualByComparingTo("-2");
        assertThat(saldo(600)).isEqualByComparingTo("8");

        // recusa no segundo insumo: devolve o primeiro
        falhas.add("recusa PRODUCAO_CONSUMO:602");
        enviar(ordem + "/apontamentos", "{\"chave\":\"b\",\"quantidadeBoa\":10}").andExpect(status().isUnprocessableEntity());
        assertThat(saldo(601)).isEqualByComparingTo("-2");

        // queda na entrada do acabado: fica pendente e o reprocesso completa sem duplicar
        falhas.clear();
        falhas.add("queda PRODUCAO_ENTRADA:600");
        String pendente = id(enviar(ordem + "/apontamentos", "{\"chave\":\"c\",\"quantidadeBoa\":10}")
                .andExpect(jsonPath("$.situacao").value("PENDENTE")));
        enviar(ordem + "/concluir", "").andExpect(status().isConflict());
        falhas.clear();
        enviar(ordem + "/apontamentos/" + pendente + "/reprocessar", "").andExpect(jsonPath("$.situacao").value("CONCLUIDO"));
        assertThat(saldo(601)).isEqualByComparingTo("-4");
        assertThat(saldo(600)).isEqualByComparingTo("18");
        // custo vai ao cadastro (e dali ao PDV) só em cada conclusão: nem na repetição, nem na recusa
        org.mockito.Mockito.verify(catalogo, org.mockito.Mockito.times(2)).atualizarCusto(org.mockito.ArgumentMatchers.eq(600L), any());

        enviar(ordem + "/concluir", "").andExpect(status().isOk())
                .andExpect(jsonPath("$.custo.materialReal").value(28.0))
                .andExpect(jsonPath("$.custo.unitarioReal").value(1.555556))
                .andExpect(jsonPath("$.custo.variacaoPercentual").value(11.11));
        enviar(ordem + "/cancelar", "").andExpect(status().isUnprocessableEntity());

        enviar(ordem + "/apontamentos/" + pendente + "/estornar", "").andExpect(jsonPath("$.situacao").value("ESTORNADO"));
        assertThat(saldo(600)).isEqualByComparingTo("8");
        assertThat(saldo(601)).isEqualByComparingTo("-2");
        mvc.perform(get(ordem).with(com("PRODUCAO_CONSULTAR", "CUSTO_CONSULTAR")))
                .andExpect(jsonPath("$.situacao").value("EM_PRODUCAO"))
                .andExpect(jsonPath("$.quantidadeProduzida").value(8.0));
    }

    @Test
    void apontamentoFalaComOEstoqueForaDaTransacaoEFalhaInesperadaLiberaAOrdem() throws Exception {
        String ficha = id(enviar("/api/v1/fichas", """
                {"empresaId":30,"produtoId":750,"descricao":"Tx","tipo":"PRODUCAO","rendimento":10,"itens":[
                 {"produtoId":751,"quantidade":2,"unidade":"KG"}]}
                """).andExpect(status().isCreated()));
        String numero = id(enviar("/api/v1/ordens",
                "{\"fichaId\":%s,\"quantidade\":10,\"depositoInsumoId\":1,\"depositoAcabadoId\":2}".formatted(ficha)));
        String ordem = "/api/v1/ordens/" + numero;
        enviar(ordem + "/liberar", "").andExpect(status().isOk());

        var emTransacao = new java.util.concurrent.atomic.AtomicBoolean(true);
        org.mockito.Mockito.doAnswer(c -> {
            emTransacao.set(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
            throw new IllegalStateException("conexão caiu");
        }).when(estoque).lancar(any());
        try {
            enviar(ordem + "/apontamentos", "{\"chave\":\"t\",\"quantidadeBoa\":10}");
        } catch (Exception esperado) {
            // sem tratador para a falha inesperada, o MockMvc pode propagá-la
        }
        assertThat(emTransacao).isFalse();
        assertThat(jdbc.queryForObject("SELECT transicao_iniciada_em FROM ordem_producao WHERE id = ?",
                java.sql.Timestamp.class, Long.valueOf(numero))).isNull();

        org.mockito.Mockito.doReturn(new EstoqueMovimentos.Movimento(1L, new BigDecimal("5"))).when(estoque).lancar(any());
        Long apontamento = jdbc.queryForObject("SELECT id FROM apontamento WHERE ordem_id = ?", Long.class,
                Long.valueOf(numero));
        enviar(ordem + "/apontamentos/" + apontamento + "/reprocessar", "")
                .andExpect(jsonPath("$.situacao").value("CONCLUIDO")).andExpect(jsonPath("$.custoMaterial").value(10.0));
        enviar(ordem + "/concluir", "").andExpect(status().isOk());
    }

    @Test
    void falhaNoEstoqueNaoMudaASituacaoEARepeticaoConclui() throws Exception {
        String ficha = id(enviar("/api/v1/fichas", """
                {"empresaId":30,"produtoId":700,"descricao":"Falha","tipo":"PRODUCAO","rendimento":10,"itens":[
                 {"produtoId":701,"quantidade":2,"unidade":"KG"}]}
                """).andExpect(status().isCreated()));
        String numero = id(enviar("/api/v1/ordens",
                "{\"fichaId\":%s,\"quantidade\":10,\"depositoInsumoId\":1,\"depositoAcabadoId\":2}".formatted(ficha)));
        String ordem = "/api/v1/ordens/" + numero;
        long ordemId = Long.parseLong(numero);
        List<Integer> reservas = new ArrayList<>(); // quantos itens cada chamada pediu
        org.mockito.Mockito.doAnswer(c -> {
            List<EstoqueMovimentos.ItemReserva> itens = c.getArgument(1);
            reservas.add(itens.size());
            if (falhas.remove("reserva")) {
                throw new BusinessException(ProducaoErrorCode.INTEGRACAO_INDISPONIVEL);
            }
            return null;
        }).when(estoque).reservar(org.mockito.ArgumentMatchers.eq(ordemId), any());

        falhas.add("reserva");
        enviar(ordem + "/liberar", "").andExpect(status().isServiceUnavailable());
        assertThat(reservas).containsExactly(1, 0); // compensa a resposta possivelmente perdida
        enviar(ordem + "/liberar", "").andExpect(status().isOk()).andExpect(jsonPath("$.situacao").value("LIBERADA"));
        enviar(ordem + "/liberar", "").andExpect(status().isUnprocessableEntity());

        reservas.clear();
        falhas.add("reserva");
        enviar(ordem + "/cancelar", "").andExpect(status().isServiceUnavailable());
        assertThat(reservas).containsExactly(0, 1); // repõe o empenho
        mvc.perform(get(ordem).with(com("PRODUCAO_CONSULTAR"))).andExpect(jsonPath("$.situacao").value("LIBERADA"));

        jdbc.update("UPDATE ordem_producao SET transicao_iniciada_em = UTC_TIMESTAMP(6) + INTERVAL 1 DAY WHERE id = ?", ordemId);
        enviar(ordem + "/cancelar", "").andExpect(status().isConflict());
        enviar(ordem + "/apontamentos", "{\"chave\":\"t\",\"quantidadeBoa\":1}").andExpect(status().isConflict());
        jdbc.update("UPDATE ordem_producao SET transicao_iniciada_em = NULL WHERE id = ?", ordemId);
        enviar(ordem + "/cancelar", "").andExpect(status().isOk()).andExpect(jsonPath("$.situacao").value("CANCELADA"));
    }

    @Test
    void roteiroEntraNoCustoPrevistoENoApontamento() throws Exception {
        String centro = id(enviar("/api/v1/centros-trabalho",
                "{\"empresaId\":30,\"nome\":\"Forno\",\"capacidadeHorasDia\":8,\"custoHora\":60,\"custoMaquinaHora\":12,\"custoIndiretoHora\":6}")
                .andExpect(status().isCreated()));
        // 10 un: material 14 + (10 de preparo + 20 de execução) min a 60/h = 44 -> 4,40/un
        String ficha = id(enviar("/api/v1/fichas", """
                {"empresaId":30,"produtoId":610,"descricao":"Com roteiro","tipo":"PRODUCAO","rendimento":10,"itens":[
                 {"produtoId":601,"quantidade":2,"unidade":"KG"},{"produtoId":602,"quantidade":1,"unidade":"KG"}],
                 "operacoes":[{"centroId":%s,"descricao":"Assar","tempoPreparacaoMin":10,"tempoExecucaoMin":20}]}
                """.formatted(centro)).andExpect(status().isCreated()));
        String ordem = "/api/v1/ordens/" + id(enviar("/api/v1/ordens",
                "{\"fichaId\":%s,\"quantidade\":10,\"depositoInsumoId\":1,\"depositoAcabadoId\":2}".formatted(ficha))
                .andExpect(status().isCreated()));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/centros-trabalho/carga").param("empresaId", "30").with(com("PRODUCAO_CONSULTAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].horasPendentes").value(0.5))
                .andExpect(jsonPath("$[0].diasDeCarga").value(0.06));
        enviar(ordem + "/liberar", "").andExpect(status().isOk());
        List<String> lancados = new ArrayList<>();
        when(contabilidade.contabilizar(any())).thenAnswer(c -> {
            br.com.cactusdigital.erp.producao.client.Contabilidade.Evento e = c.getArgument(0);
            if (e.evento().equals("PRODUCAO_TRANSFORMACAO") && falhas.contains("sem regra")) {
                return "sem regra de transformação";
            }
            lancados.add(e.evento() + " " + e.valor().toPlainString());
            return null;
        });
        falhas.add("sem regra");
        String apontamento = id(enviar(ordem + "/apontamentos",
                "{\"chave\":\"h\",\"quantidadeBoa\":10,\"horas\":[{\"centroId\":%s,\"minutos\":45}]}".formatted(centro))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.custoOperacao").value(45.0))
                .andExpect(jsonPath("$.avisoContabil").value(
                        "sem regra de transformação; Entrada do acabado aguarda o custo de transformação")));
        assertThat(lancados).containsExactly("PRODUCAO_CONSUMO 14.00");
        falhas.clear();
        lancados.clear();
        enviar(ordem + "/apontamentos/" + apontamento + "/reprocessar", "")
                .andExpect(jsonPath("$.avisoContabil").doesNotExist());
        assertThat(lancados).containsExactly("PRODUCAO_CONSUMO 14.00", "PRODUCAO_TRANSFORMACAO 45.00",
                "PRODUCAO_ENTRADA 59.00");
        mvc.perform(get(ordem).with(com("PRODUCAO_CONSULTAR", "CUSTO_CONSULTAR")))
                .andExpect(jsonPath("$.custo.previstoUnitario").value(4.4))
                .andExpect(jsonPath("$.custo.unitarioReal").value(5.9))
                .andExpect(jsonPath("$.custo.componentes[*].previstoUnitario").value(contains(1.4, 2.1, 0.6, 0.3)))
                .andExpect(jsonPath("$.custo.componentes[*].realUnitario").value(contains(1.4, 3.15, 0.9, 0.45)))
                .andExpect(jsonPath("$.operacoes[0].minutosApontados").value(45.0));
        mvc.perform(get("/api/v1/ordens/producao-por-produto?empresaId=30&desde=2000-01-01T00:00:00Z")
                        .with(com("PRODUCAO_CONSULTAR", "CUSTO_CONSULTAR")))
                .andExpect(jsonPath("$[?(@.produtoId==610)].boa").value(contains(10.0)))
                .andExpect(jsonPath("$[?(@.produtoId==610)].real").value(contains(59.0)))
                .andExpect(jsonPath("$[?(@.produtoId==610)].previsto").value(contains(44.0)));
        enviar(ordem + "/apontamentos/" + apontamento + "/estornar", "").andExpect(jsonPath("$.situacao").value("ESTORNADO"));
        org.mockito.Mockito.verify(contabilidade).estornar(30L, "PRODUCAO_TRANSFORMACAO", Long.valueOf(apontamento));
        enviar(ordem + "/concluir", "").andExpect(status().isOk()); // solta o empenho: o banco é compartilhado
    }

    @org.springframework.beans.factory.annotation.Autowired
    br.com.cactusdigital.erp.producao.service.ReenvioContabil reenvio;

    @Test
    void contabilidadeForaDoArReenviaSozinho() throws Exception {
        String ficha = id(enviar("/api/v1/fichas", """
                {"empresaId":30,"produtoId":620,"descricao":"Reenvio","tipo":"PRODUCAO","rendimento":10,"itens":[
                 {"produtoId":601,"quantidade":2,"unidade":"KG"}]}
                """).andExpect(status().isCreated()));
        String ordem = "/api/v1/ordens/" + id(enviar("/api/v1/ordens",
                "{\"fichaId\":%s,\"quantidade\":10,\"depositoInsumoId\":1,\"depositoAcabadoId\":2}".formatted(ficha))
                .andExpect(status().isCreated()));
        enviar(ordem + "/liberar", "").andExpect(status().isOk());
        when(contabilidade.contabilizar(any())).thenReturn(
                "Não contabilizado: contabilidade indisponível, "
                        + br.com.cactusdigital.erp.producao.client.Contabilidade.REENVIO);
        String apontamento = id(enviar(ordem + "/apontamentos", "{\"chave\":\"r\",\"quantidadeBoa\":10}")
                .andExpect(status().isCreated()));
        String pendente = "SELECT COUNT(*) FROM apontamento WHERE contabil_proxima IS NOT NULL AND id = " + apontamento;
        assertThat(jdbc.queryForObject(pendente, Integer.class)).isEqualTo(1);

        when(contabilidade.contabilizar(any())).thenReturn(null);
        jdbc.update("UPDATE apontamento SET contabil_proxima = '2000-01-01' WHERE id = " + apontamento);
        reenvio.reenviar();

        assertThat(jdbc.queryForObject(pendente, Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT aviso_contabil FROM apontamento WHERE id = " + apontamento,
                String.class)).isNull();
        enviar(ordem + "/concluir", "").andExpect(status().isOk());
    }
}
