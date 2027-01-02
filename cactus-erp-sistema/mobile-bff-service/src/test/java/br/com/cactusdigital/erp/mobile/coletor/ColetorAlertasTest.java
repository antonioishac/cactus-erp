package br.com.cactusdigital.erp.mobile.coletor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.mobile.dto.SincronizacaoResultado;
import br.com.cactusdigital.erp.mobile.dto.SincronizarAlertasRequest;
import br.com.cactusdigital.erp.mobile.repository.AlertaHistoricoRepository;
import br.com.cactusdigital.erp.mobile.repository.PushAssinaturaRepository;
import br.com.cactusdigital.erp.mobile.service.AlertaHistoricoService;
import br.com.cactusdigital.erp.mobile.service.AvisoMargemEmail;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ColetorAlertasTest {

    @Test
    void montaAsMesmasChavesDoWebENaoAvaliaFonteForaDoAr() {
        var fontes = mock(FontesErp.class);
        var historico = mock(AlertaHistoricoService.class);
        var assinaturas = mock(PushAssinaturaRepository.class);
        var alertas = mock(AlertaHistoricoRepository.class);
        when(assinaturas.empresas()).thenReturn(List.of(1L));
        when(alertas.empresas()).thenReturn(List.of(1L));
        var fuso = ZoneId.of("America/Sao_Paulo");
        var hoje = LocalDate.now(fuso);
        when(fontes.notasRejeitadas(1L)).thenThrow(new IllegalStateException("fora do ar"));
        when(fontes.pagarAte(eq(1L), any())).thenReturn(List.of(
                new FontesErp.Titulo(7L, "Aluguel", null, hoje.minusDays(1), BigDecimal.TEN),
                new FontesErp.Titulo(8L, null, null, hoje, BigDecimal.ONE)));
        when(fontes.reposicao(1L)).thenReturn(List.of(
                new FontesErp.Reposicao(3L, "Café", "REPOR_AGORA", BigDecimal.ONE),
                new FontesErp.Reposicao(4L, "Sal", "PLANEJAR", BigDecimal.TEN)));

        when(fontes.registrosPdv(1L, "ERRO", "desc")).thenReturn(List.of(
                new FontesErp.RegistroPdv(5L, "VENDA_PDV", "CX1", "produto inexistente", Instant.now())));
        when(fontes.registrosPdv(1L, "RECEBIDO", "asc")).thenReturn(List.of(
                new FontesErp.RegistroPdv(6L, "SANGRIA", "CX1", null, Instant.now().minusSeconds(7200)),
                new FontesErp.RegistroPdv(9L, "SANGRIA", "CX1", null, Instant.now())));

        when(fontes.lotesVencendo(1L, 7)).thenReturn(List.of(
                new FontesErp.Lote(11L, "L1", "Iogurte", 2L, "Loja", hoje.minusDays(1), -1)));

        new ColetorAlertas(fontes, historico, alertas, assinaturas, fuso, mock(AvisoMargemEmail.class)).coletar();

        var pedido = ArgumentCaptor.forClass(SincronizarAlertasRequest.class);
        verify(historico).sincronizar(eq(1L), isNull(), pedido.capture());
        assertThat(pedido.getValue().tiposAvaliados()).containsExactly("pagar-vencidos", "pagar-hoje", "reposicao", "validade-lote", "sync-erro", "sync-parada");
        assertThat(pedido.getValue().itens()).extracting(i -> i.tipo() + " " + i.chave())
                .containsExactly("pagar-vencidos Aluguel|7", "pagar-hoje Título #8|8", "reposicao Café|3",
                        "validade-lote 11|2",
                        "sync-erro Venda · loja 1|5", "sync-parada Sangria · loja 1|6");
    }

    @Test
    void margemAbaixoDoAlvoSemValoresESemResolverQuandoNadaFoiCalculado() {
        var fontes = mock(FontesErp.class);
        var historico = mock(AlertaHistoricoService.class);
        var assinaturas = mock(PushAssinaturaRepository.class);
        when(assinaturas.empresas()).thenReturn(List.of(1L, 2L));
        when(fontes.perfisPreco(1L)).thenReturn(List.of(new FontesErp.Perfil(4L, "Balcão", "ATIVO"),
                new FontesErp.Perfil(5L, "Antigo", "INATIVO")));
        when(fontes.margens(4L)).thenReturn(new FontesErp.AlertaMargem(2, 0, List.of(new FontesErp.Margem(9L, "Pão"))));
        when(fontes.perfisPreco(2L)).thenReturn(List.of(new FontesErp.Perfil(6L, "Loja", "ATIVO")));
        when(fontes.margens(6L)).thenReturn(new FontesErp.AlertaMargem(0, 3, List.of()));

        when(historico.sincronizar(any(), isNull(), any())).thenReturn(new SincronizacaoResultado(1, 0, 0, 0));
        var email = mock(AvisoMargemEmail.class);

        new ColetorAlertas(fontes, historico, mock(AlertaHistoricoRepository.class), assinaturas,
                ZoneId.of("America/Sao_Paulo"), email).coletarMargem();
        verify(email).avisar(1L, List.of("Pão · Balcão"));

        var pedido = ArgumentCaptor.forClass(SincronizarAlertasRequest.class);
        verify(historico).sincronizar(eq(1L), isNull(), pedido.capture());
        assertThat(pedido.getValue().tiposAvaliados()).containsExactly("margem-baixa");
        assertThat(pedido.getValue().itens()).extracting(i -> i.chave() + " " + i.titulo())
                .containsExactly("9|4 Pão · Balcão");
        verifyNoMoreInteractions(historico);
    }
}
