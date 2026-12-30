package br.com.cactuserp.pdv.controllers;

import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.config.StageManager;
import br.com.cactuserp.pdv.service.*;
import br.com.cactuserp.pdv.service.dto.ProdutoVenda;
import javafx.collections.ObservableList;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** O controller é singleton: o logout precisa esvaziar a venda do operador anterior. */
class Pdv4ControllerLogoutTest {

    @SuppressWarnings("unchecked")
    @Test
    void logoutEsvaziaItensEClienteDoOperadorAnterior() throws Exception {
        Pdv4Controller c = new Pdv4Controller(mock(StageManager.class), mock(ProdutoService.class),
                mock(ProdutoImagemService.class), mock(SessaoPdv.class), mock(VendaService.class),
                mock(LoginService.class), mock(IntegracaoContaPdvService.class), mock(BalancaService.class),
                mock(TefOperacoesController.class), mock(FaixaPrecoService.class),
                mock(ContaSalaoAcoes.class), mock(br.com.cactuserp.pdv.service.ImpressaoService.class),
                mock(br.com.cactuserp.pdv.service.OrcamentoErpService.class), false, 7);
        Field f = Pdv4Controller.class.getDeclaredField("itensVenda");
        f.setAccessible(true);
        ObservableList<ProdutoVenda> itens = (ObservableList<ProdutoVenda>) f.get(c);
        itens.add(mock(ProdutoVenda.class));
        assertThat(itens).hasSize(1);

        c.notificarLogout();

        assertThat(itens).isEmpty();
    }
}
