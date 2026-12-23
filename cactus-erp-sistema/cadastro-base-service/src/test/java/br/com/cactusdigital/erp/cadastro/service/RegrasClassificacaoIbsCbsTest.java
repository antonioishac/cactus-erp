package br.com.cactusdigital.erp.cadastro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.cadastro.entity.ClassificacaoTributariaIbsCbs;
import br.com.cactusdigital.erp.cadastro.entity.CstIbsCbs;
import org.junit.jupiter.api.Test;

/** O que a configuração tributária aceita de IBS/CBS, com e sem o flag dos CST com grupos próprios. */
class RegrasClassificacaoIbsCbsTest {

    private final RegrasClassificacaoIbsCbs desligado = new RegrasClassificacaoIbsCbs(false);
    private final RegrasClassificacaoIbsCbs ligado = new RegrasClassificacaoIbsCbs(true);

    @Test
    void cstPadraoSempreAceitos() {
        for (String cst : new String[] {"000", "010", "011", "200", "400", "410"}) {
            assertThat(desligado.cstSuportado(cst)).as(cst).isTrue();
            assertThat(ligado.cstSuportado(cst)).as(cst).isTrue();
        }
        assertThat(desligado.motivoNaoSuportada(classificacao("000", false, true, false))).isEmpty();
    }

    @Test
    void diferimentoESuspensaoSoComOFlag() {
        for (String cst : new String[] {"510", "515", "550"}) {
            assertThat(desligado.cstSuportado(cst)).as(cst).isFalse();
            assertThat(ligado.cstSuportado(cst)).as(cst).isTrue();
        }
        assertThat(desligado.motivoNaoSuportada(classificacao("510", false, true, false)).orElseThrow()).contains("CST 510");
        assertThat(ligado.motivoNaoSuportada(classificacao("510", false, true, false))).isEmpty();
        assertThat(ligado.motivoNaoSuportada(classificacao("550", true, true, false))).isEmpty();
    }

    @Test
    void tributacaoRegularSoComOFlag() {
        // 200022/200024: CST 200 (suportado) mas com ind_gTribRegular=1
        assertThat(desligado.motivoNaoSuportada(classificacao("200", true, true, false)).orElseThrow()).contains("gTribRegular");
        assertThat(ligado.motivoNaoSuportada(classificacao("200", true, true, false))).isEmpty();
    }

    @Test
    void cstSemFonteDeDadoSaoRecusadosMesmoLigado() {
        for (String cst : new String[] {"220", "221", "222", "620", "800", "810", "811", "820", "830"}) {
            assertThat(ligado.cstSuportado(cst)).as(cst).isFalse();
            assertThat(ligado.motivoNaoSuportada(classificacao(cst, false, true, false))).as(cst).isPresent();
        }
    }

    @Test
    void classificacaoQueNaoEAceitaEmNfeNemNfceEhRecusada() {
        assertThat(ligado.motivoNaoSuportada(classificacao("000", false, false, false)).orElseThrow()).contains("NF-e nem NFC-e");
    }

    private static ClassificacaoTributariaIbsCbs classificacao(String cst, boolean regular, boolean aceitaNfe, boolean aceitaNfce) {
        CstIbsCbs tabelaCst = mock(CstIbsCbs.class);
        when(tabelaCst.getCodigo()).thenReturn(cst);
        when(tabelaCst.getDescricao()).thenReturn("CST " + cst);
        ClassificacaoTributariaIbsCbs classificacao = mock(ClassificacaoTributariaIbsCbs.class);
        when(classificacao.getCst()).thenReturn(tabelaCst);
        when(classificacao.isTributacaoRegular()).thenReturn(regular);
        when(classificacao.isAceitaNfe()).thenReturn(aceitaNfe);
        when(classificacao.isAceitaNfce()).thenReturn(aceitaNfce);
        return classificacao;
    }
}
