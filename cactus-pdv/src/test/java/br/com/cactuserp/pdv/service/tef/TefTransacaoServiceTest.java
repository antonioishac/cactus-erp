package br.com.cactuserp.pdv.service.tef;

import br.com.cactuserp.pdv.entity.PdvTefTransacao;
import br.com.cactuserp.pdv.entity.StatusTef;
import br.com.cactuserp.pdv.entity.TipoTransacaoTef;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Ciclo da transação TEF contra o cliente SIMULADO (determinístico). Não valida nenhum TEF real. */
class TefTransacaoServiceTest {

    private TefTestSupport s;
    private TefTransacaoService service;

    @BeforeEach
    void setUp() {
        s = new TefTestSupport();
        service = s.service();
    }

    private PdvTefTransacao autorizar(String valor) {
        return service.autorizar(10L, 1, TipoTransacaoTef.CREDITO, new BigDecimal(valor), 1, 1L, 1L);
    }

    @Test
    @DisplayName("aprovação persiste NSU/autorização/bandeira/rede/comprovantes e aguarda CNF")
    void aprovacao() {
        PdvTefTransacao t = autorizar("50.00");
        assertThat(t.getSituacao()).isEqualTo(StatusTef.APROVADA);
        assertThat(t.getNsu()).isNotBlank();
        assertThat(t.getNsuHost()).isNotBlank();
        assertThat(t.getAutorizacao()).isNotBlank();
        assertThat(t.getBandeira()).isEqualTo("VISA");
        assertThat(t.getRede()).isEqualTo("SIMULADA");
        assertThat(t.getComprovanteLoja()).contains("VIA ESTABELECIMENTO");
        assertThat(t.getComprovanteCliente()).contains("VIA CLIENTE");
        assertThat(t.getReferencia()).isEqualTo("T10-1-1");
    }

    @Test
    @DisplayName("CNF é idempotente e leva a CONFIRMADA")
    void confirmacao() {
        PdvTefTransacao t = autorizar("50.00");
        assertThat(service.confirmar(t.getId())).isTrue();
        assertThat(service.confirmar(t.getId())).isTrue();
        assertThat(s.banco.get(t.getId()).getSituacao()).isEqualTo(StatusTef.CONFIRMADA);
        assertThat(s.host.estadoNoHost(t.getReferencia())).isEqualTo(ClienteTefSimulado.EstadoHost.CONFIRMADA);
    }

    @Test
    @DisplayName("negativa não gera NSU e fica NEGADA")
    void negada() {
        PdvTefTransacao t = autorizar("50.01");
        assertThat(t.getSituacao()).isEqualTo(StatusTef.NEGADA);
        assertThat(t.getNsu()).isNull();
        assertThat(t.getMensagem()).contains("negada");
    }

    @Test
    @DisplayName("timeout com o host JÁ tendo aprovado: nunca vira venda, é desfeito (NCN)")
    void timeoutHostAprovou() {
        PdvTefTransacao t = autorizar("50.02");
        assertThat(t.getSituacao()).isEqualTo(StatusTef.DESFEITA);
        assertThat(s.host.estadoNoHost(t.getReferencia())).isEqualTo(ClienteTefSimulado.EstadoHost.DESFEITA);
    }

    @Test
    @DisplayName("timeout com host fora do ar: fica INCERTA e é desfeita quando o host volta")
    void timeoutHostForaDoAr() {
        s.host.hostIndisponivel = false;
        // aprova no host, mas a consulta posterior falha (host cai logo após a resposta perdida)
        ClienteTefSimulado host = s.host;
        PdvTefTransacao t = autorizar("50.02");
        // reconstrói o cenário: transação INCERTA com host indisponível
        PdvTefTransacao incerta = new PdvTefTransacao();
        incerta.setReferencia("T11-1-1");
        incerta.setIdPdvVendaCabecalho(11L);
        incerta.setSequencia(1);
        incerta.setTipo(TipoTransacaoTef.CREDITO);
        incerta.setValor(new BigDecimal("30.02"));
        incerta.setDataCriacao(java.time.LocalDateTime.now());
        incerta.setDataAtualizacao(incerta.getDataCriacao());
        incerta = s.gravador.gravar(incerta);
        host.efetuar(new ClienteTef.Solicitacao("T11-1-1", TipoTransacaoTef.CREDITO, new BigDecimal("30.02"), 1, 11L));
        host.hostIndisponivel = true;
        PdvTefTransacao r = service.resolverPendente(incerta);
        assertThat(r.getSituacao()).isEqualTo(StatusTef.INCERTA);
        assertThat(r.getTentativasResolucao()).isEqualTo(1);
        host.hostIndisponivel = false;
        r = service.resolverPendente(r);
        assertThat(r.getSituacao()).isEqualTo(StatusTef.DESFEITA);
        assertThat(t.getSituacao()).isEqualTo(StatusTef.DESFEITA);
    }

    @Test
    @DisplayName("erro de comunicação sem registro no host vira NEGADA (host garante que não existe)")
    void erroSemRegistro() {
        PdvTefTransacao t = autorizar("50.03");
        assertThat(t.getSituacao()).isEqualTo(StatusTef.NEGADA);
        assertThat(t.getMensagem()).contains("Sem registro");
    }

    @Test
    @DisplayName("idempotência: reentrada com mesmos dados não cobra de novo")
    void reentrada() {
        PdvTefTransacao a = autorizar("50.00");
        PdvTefTransacao b = autorizar("50.00");
        assertThat(b.getId()).isEqualTo(a.getId());
        assertThat(s.host.chamadasEfetuar()).isEqualTo(1);
        assertThat(s.todas()).hasSize(1);
    }

    @Test
    @DisplayName("nova tentativa após negada gera nova referência")
    void novaTentativa() {
        autorizar("50.01");
        PdvTefTransacao b = autorizar("50.00");
        assertThat(b.getReferencia()).isEqualTo("T10-1-2");
        assertThat(b.getSituacao()).isEqualTo(StatusTef.APROVADA);
    }

    @Test
    @DisplayName("NCN desfaz aprovada e é idempotente; confirmada não se desfaz")
    void desfazimento() {
        PdvTefTransacao t = autorizar("50.00");
        assertThat(service.desfazer(t.getId())).isTrue();
        assertThat(service.desfazer(t.getId())).isTrue();
        assertThat(s.banco.get(t.getId()).getSituacao()).isEqualTo(StatusTef.DESFEITA);
        PdvTefTransacao c = service.autorizar(10L, 2, TipoTransacaoTef.DEBITO, new BigDecimal("20.00"), 1, 1L, 1L);
        service.confirmar(c.getId());
        assertThatThrownBy(() -> service.desfazer(c.getId())).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("NCN com host indisponível mantém APROVADA (pendência) e conta a tentativa")
    void desfazimentoFalha() {
        PdvTefTransacao t = autorizar("50.00");
        s.host.falhasDeDesfazimento.set(1);
        assertThat(service.desfazer(t.getId())).isFalse();
        assertThat(s.banco.get(t.getId()).getSituacao()).isEqualTo(StatusTef.APROVADA);
        assertThat(s.banco.get(t.getId()).getTentativasResolucao()).isEqualTo(1);
        assertThat(service.desfazer(t.getId())).isTrue();
    }

    @Test
    @DisplayName("CNF que falha mantém APROVADA; nova tentativa conclui")
    void confirmacaoFalha() {
        PdvTefTransacao t = autorizar("50.05");
        assertThat(service.confirmar(t.getId())).isFalse();
        assertThat(s.banco.get(t.getId()).getSituacao()).isEqualTo(StatusTef.APROVADA);
        assertThat(service.confirmar(t.getId())).isTrue();
        assertThat(s.banco.get(t.getId()).getSituacao()).isEqualTo(StatusTef.CONFIRMADA);
    }

    @Test
    @DisplayName("cancelamento (CNC): grava NSU/comprovante/motivo, é idempotente")
    void cancelamento() {
        PdvTefTransacao t = autorizar("80.00");
        service.confirmar(t.getId());
        PdvTefTransacao c = service.cancelar(t.getId(), "Cliente desistiu da compra", 7L);
        assertThat(c.getSituacao()).isEqualTo(StatusTef.CANCELADA);
        assertThat(c.getNsuCancelamento()).isNotBlank();
        assertThat(c.getComprovanteCancelamento()).contains("CANCELAMENTO");
        assertThat(c.getIdGerenteCancelamento()).isEqualTo(7L);
        PdvTefTransacao de_novo = service.cancelar(t.getId(), "Cliente desistiu da compra", 7L);
        assertThat(de_novo.getNsuCancelamento()).isEqualTo(c.getNsuCancelamento());
    }

    @Test
    @DisplayName("cancelamento recusado pela adquirente: lança e a transação continua CONFIRMADA")
    void cancelamentoRecusado() {
        PdvTefTransacao t = autorizar("80.04");
        service.confirmar(t.getId());
        assertThatThrownBy(() -> service.cancelar(t.getId(), "Cliente desistiu da compra", 7L))
                .isInstanceOf(TefException.class).hasMessageContaining("recusado");
        assertThat(s.banco.get(t.getId()).getSituacao()).isEqualTo(StatusTef.CONFIRMADA);
    }

    @Test
    @DisplayName("cancelarDaVenda cancela só o que está ativo")
    void cancelarDaVenda() {
        PdvTefTransacao a = autorizar("40.00");
        service.confirmar(a.getId());
        PdvTefTransacao b = service.autorizar(10L, 2, TipoTransacaoTef.PIX, new BigDecimal("10.00"), 1, 1L, 1L);
        service.confirmar(b.getId());
        assertThat(service.cancelarDaVenda(10L, "motivo valido aqui", 7L)).hasSize(2)
                .allMatch(x -> x.getSituacao() == StatusTef.CANCELADA);
        assertThat(service.temTefAtivo(10L)).isFalse();
    }

    @Test
    @DisplayName("TEF desligado: recusa a autorização, nada é gravado")
    void tefDesligado() {
        org.mockito.Mockito.when(s.provider.exigir()).thenThrow(new TefException("TEF não está habilitado"));
        assertThatThrownBy(() -> autorizar("50.00")).isInstanceOf(TefException.class);
        assertThat(s.todas()).isEmpty();
    }

    @Test
    @DisplayName("máquina de estados rejeita saltos inválidos")
    void maquinaDeEstados() {
        assertThat(StatusTef.APROVADA.podeIrPara(StatusTef.CANCELADA)).isFalse();
        assertThat(StatusTef.CONFIRMADA.podeIrPara(StatusTef.DESFEITA)).isFalse();
        assertThat(StatusTef.DESFEITA.destinos()).isEmpty();
        PdvTefTransacao t = new PdvTefTransacao();
        t.setReferencia("x");
        assertThatThrownBy(() -> t.transitar(StatusTef.CONFIRMADA)).isInstanceOf(IllegalStateException.class);
    }
}
