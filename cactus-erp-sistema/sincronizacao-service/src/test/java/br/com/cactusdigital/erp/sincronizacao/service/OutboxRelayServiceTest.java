package br.com.cactusdigital.erp.sincronizacao.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.sincronizacao.config.RabbitConfig;
import br.com.cactusdigital.erp.sincronizacao.entity.RegistroSincronizacao;
import br.com.cactusdigital.erp.sincronizacao.entity.StatusRegistroSincronizacao;
import br.com.cactusdigital.erp.sincronizacao.entity.TipoRegistroSincronizacao;
import br.com.cactusdigital.erp.sincronizacao.repository.RegistroSincronizacaoRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Outbox: publica pendentes com os campos que cada consumidor exige e nunca perde um registro se o broker cair. */
class OutboxRelayServiceTest {

    private final RegistroSincronizacaoRepository repository = mock(RegistroSincronizacaoRepository.class);
    private final RabbitTemplate rabbit = mock(RabbitTemplate.class);
    private final ObjectMapper mapper = new ObjectMapper();
    private final OutboxRelayService relay = new OutboxRelayService(repository, rabbit, mapper);

    private static RegistroSincronizacao registro(long id, TipoRegistroSincronizacao tipo, String payload) {
        RegistroSincronizacao r = RegistroSincronizacao.builder().lojaId(7L).dispositivoId("PDV-1").tipoRegistro(tipo)
                .idOrigem("42").chaveIdempotencia("k" + id).payload(payload).status(StatusRegistroSincronizacao.RECEBIDO).build();
        r.setId(id);
        return r;
    }

    @Test
    void estoqueMovimentoVaiParaAFilaDeEstoqueComLojaEDispositivo() throws Exception {
        RegistroSincronizacao r = registro(1, TipoRegistroSincronizacao.ESTOQUE_MOVIMENTO, "{\"produtoId\":1}");
        when(repository.findByStatus(StatusRegistroSincronizacao.RECEBIDO)).thenReturn(List.of(r));

        relay.relay();

        ArgumentCaptor<String> mensagem = ArgumentCaptor.forClass(String.class);
        verify(rabbit).convertAndSend(eq(RabbitConfig.EXCHANGE), eq(RabbitConfig.ROUTING_KEY_ESTOQUE_MOVIMENTO), mensagem.capture());
        JsonNode json = mapper.readTree(mensagem.getValue());
        assertThat(json.get("registroId").asLong()).isEqualTo(1);
        // Loja e dispositivo vão junto: a devolução acha a composição pelo item da venda, local de cada PDV.
        assertThat(json.get("lojaId").asLong()).isEqualTo(7);
        assertThat(json.get("dispositivoId").asString()).isEqualTo("PDV-1");
        assertThat(json.has("tipoRegistro")).isFalse();
        assertThat(r.getStatus()).isEqualTo(StatusRegistroSincronizacao.PUBLICADO);
        verify(repository).save(r);
    }

    @Test
    void vendaDoPdvLevaLojaDispositivoETipoParaOConsumidor() throws Exception {
        RegistroSincronizacao r = registro(2, TipoRegistroSincronizacao.VENDA_PDV, "{\"valorFinal\":10}");

        relay.publicarUm(r);

        ArgumentCaptor<String> mensagem = ArgumentCaptor.forClass(String.class);
        verify(rabbit).convertAndSend(eq(RabbitConfig.EXCHANGE), eq(RabbitConfig.ROUTING_KEY_VENDAS_PDV), mensagem.capture());
        JsonNode json = mapper.readTree(mensagem.getValue());
        assertThat(json.get("tipoRegistro").asString()).isEqualTo("VENDA_PDV");
        assertThat(json.get("lojaId").asLong()).isEqualTo(7);
        assertThat(json.get("dispositivoId").asString()).isEqualTo("PDV-1");
        assertThat(json.get("idOrigem").asString()).isEqualTo("42");
        assertThat(json.get("valorFinal").asInt()).isEqualTo(10);
    }

    @Test
    void caixaEFiadoVaoParaAFilaFinanceira() {
        relay.publicarUm(registro(3, TipoRegistroSincronizacao.SANGRIA, "{}"));
        verify(rabbit).convertAndSend(eq(RabbitConfig.EXCHANGE), eq(RabbitConfig.ROUTING_KEY_FINANCEIRO_PDV), any(String.class));
    }

    @Test
    void brokerForaDoArMantemORegistroPendenteParaOProximoCiclo() {
        RegistroSincronizacao r = registro(4, TipoRegistroSincronizacao.VENDA_PDV, "{}");
        doThrow(new AmqpConnectException(new RuntimeException("sem broker")))
                .when(rabbit).convertAndSend(any(String.class), any(String.class), any(String.class));

        relay.publicarUm(r);

        assertThat(r.getStatus()).isEqualTo(StatusRegistroSincronizacao.RECEBIDO);
        verify(repository, never()).save(any());
    }

    @Test
    void umRegistroComPayloadCorrompidoNaoImpedeOsDemais() {
        RegistroSincronizacao ruim = registro(5, TipoRegistroSincronizacao.VENDA_PDV, "isto-nao-e-json");
        RegistroSincronizacao bom = registro(6, TipoRegistroSincronizacao.VENDA_PDV, "{}");
        when(repository.findByStatus(StatusRegistroSincronizacao.RECEBIDO)).thenReturn(List.of(ruim, bom));

        relay.relay();

        assertThat(ruim.getStatus()).isEqualTo(StatusRegistroSincronizacao.RECEBIDO);
        assertThat(bom.getStatus()).isEqualTo(StatusRegistroSincronizacao.PUBLICADO);
    }
}
