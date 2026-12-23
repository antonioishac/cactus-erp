package br.com.cactuserp.pdv.service;

import br.com.cactuserp.pdv.service.dto.SituacaoSincronizacao.Estado;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class EstadoSincronizacaoTest {

    private static final Instant T0 = Instant.parse("2026-12-23T10:00:00Z");

    private EstadoSincronizacao ligado() { return new EstadoSincronizacao(true, "1", "loja-1", "x"); }

    @Test
    void desligadaPorPadrao() {
        var s = new EstadoSincronizacao(false, "", "", "").situacao(T0);
        assertThat(s.estado()).isEqualTo(Estado.DESLIGADA);
        assertThat(s.texto()).contains("Sincronização desligada").contains("produtos do ERP não serão atualizados");
    }

    @Test
    void ligadaSemCredenciaisEhErro() {
        assertThat(new EstadoSincronizacao(true, "1", "", "").situacao(T0).estado()).isEqualTo(Estado.ERRO);
    }

    @Test
    void okMostraMinutos() {
        var e = ligado();
        e.sucesso(T0);
        var s = e.situacao(T0.plusSeconds(7 * 60 + 5));
        assertThat(s.estado()).isEqualTo(Estado.OK);
        assertThat(s.texto()).isEqualTo("Sincronizado há 7 min");
    }

    @Test
    void sincronizandoEErroComCausaCurta() {
        var e = ligado();
        e.iniciou();
        assertThat(e.situacao(T0).estado()).isEqualTo(Estado.SINCRONIZANDO);
        e.erro("Falha de comunicação com o ERP em GET /api/v1/sync/produtos: Connection refused");
        var s = e.situacao(T0);
        assertThat(s.estado()).isEqualTo(Estado.ERRO);
        assertThat(s.texto()).contains("ERP inalcançável").doesNotContain("Connection refused");
    }

    @Test
    void sucessoLimpaErro() {
        var e = ligado();
        e.erro("ERP respondeu 403 em GET x: corpo");
        assertThat(e.situacao(T0).texto()).contains("403");
        e.sucesso(T0);
        assertThat(e.situacao(T0).estado()).isEqualTo(Estado.OK);
    }
}
