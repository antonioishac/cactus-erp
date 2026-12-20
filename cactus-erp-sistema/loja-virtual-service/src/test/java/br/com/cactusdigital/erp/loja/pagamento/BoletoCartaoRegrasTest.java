package br.com.cactusdigital.erp.loja.pagamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactusdigital.erp.loja.entity.SituacaoPagamento;
import br.com.cactusdigital.erp.loja.pagamento.boleto.BoletoBancario;
import br.com.cactusdigital.erp.loja.pagamento.cartao.Antifraude;
import br.com.cactusdigital.erp.loja.pagamento.cartao.CartaoUtil;
import br.com.cactusdigital.erp.loja.pagamento.cartao.Parcelamento;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

class BoletoCartaoRegrasTest {

    // ---------------------------------------------------------------- boleto

    @Test
    void linhaDigitavelDeExemploConhecidoEValida() {
        // exemplo clássico da documentação de cobrança do Banco do Brasil
        assertThat(BoletoBancario.linhaDigitavelValida("00190.50095 40144.816069 06809.350314 3 37370000000100")).isTrue();
        assertThat(BoletoBancario.linhaDigitavelValida("00190500954014481606906809350314337370000000100")).isTrue();
    }

    @Test
    void qualquerDigitoAlteradoInvalidaALinha() {
        String ok = "00190.50095 40144.816069 06809.350314 3 37370000000100";
        assertThat(BoletoBancario.linhaDigitavelValida(ok.replace("40144", "40145"))).isFalse();
        assertThat(BoletoBancario.linhaDigitavelValida(ok.replace(" 3 ", " 4 "))).isFalse();
        assertThat(BoletoBancario.linhaDigitavelValida("123")).isFalse();
        assertThat(BoletoBancario.linhaDigitavelValida(null)).isFalse();
    }

    @Test
    void boletoEmitidoTemLinhaValidaEBarrasConsistentes() {
        var b = BoletoBancario.emitir("999", "1234170000000000000000123", new BigDecimal("199.90"), LocalDate.of(2026, 12, 25));
        assertThat(b.codigoBarras()).hasSize(44).startsWith("9999");
        assertThat(b.linhaDigitavel()).matches("\\d{5}\\.\\d{5} \\d{5}\\.\\d{6} \\d{5}\\.\\d{6} \\d \\d{14}");
        assertThat(BoletoBancario.linhaDigitavelValida(b.linhaDigitavel())).isTrue();
        assertThat(BoletoBancario.codigoBarrasDe(b.linhaDigitavel())).isEqualTo(b.codigoBarras());
        assertThat(b.codigoBarras().substring(9, 19)).isEqualTo("0000019990");
    }

    @Test
    void fatorDeVencimentoReiniciaEm1000ApartirDe22Fev2025() {
        assertThat(BoletoBancario.emitir("001", "0".repeat(25), BigDecimal.TEN, LocalDate.of(2025, 2, 21)).codigoBarras().substring(5, 9))
                .isEqualTo("9999");
        assertThat(BoletoBancario.emitir("001", "0".repeat(25), BigDecimal.TEN, LocalDate.of(2025, 2, 22)).codigoBarras().substring(5, 9))
                .isEqualTo("1000");
        assertThat(BoletoBancario.emitir("001", "0".repeat(25), BigDecimal.TEN, LocalDate.of(2026, 12, 25)).codigoBarras().substring(5, 9))
                .isEqualTo("1671");
        assertThatThrownBy(() -> BoletoBancario.emitir("00", "0".repeat(25), BigDecimal.TEN, LocalDate.of(2026, 1, 1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ---------------------------------------------------------------- cartão

    @Test
    void luhnEBandeira() {
        assertThat(CartaoUtil.luhnValido("4111 1111 1111 1111")).isTrue();
        assertThat(CartaoUtil.luhnValido("4111 1111 1111 1112")).isFalse();
        assertThat(CartaoUtil.bandeira("4111111111111111")).isEqualTo("VISA");
        assertThat(CartaoUtil.bandeira("5555555555554444")).isEqualTo("MASTERCARD");
        assertThat(CartaoUtil.bandeira("2223003122003222")).isEqualTo("MASTERCARD");
        assertThat(CartaoUtil.bandeira("378282246310005")).isEqualTo("AMEX");
        assertThat(CartaoUtil.bandeira("6362970000457013")).isEqualTo("ELO");
        assertThat(CartaoUtil.bandeira("6062825624254001")).isEqualTo("HIPERCARD");
        assertThat(CartaoUtil.bandeira("9999999999999999")).isEqualTo("DESCONHECIDA");
    }

    @Test
    void validadeECvv() {
        YearMonth hoje = YearMonth.of(2026, 12);
        assertThat(CartaoUtil.validadeValida(12, 2026, hoje)).isTrue();
        assertThat(CartaoUtil.validadeValida(11, 2026, hoje)).isFalse();
        assertThat(CartaoUtil.validadeValida(1, 27, hoje)).isTrue();
        assertThat(CartaoUtil.validadeValida(13, 2030, hoje)).isFalse();
        assertThat(CartaoUtil.validadeValida(1, 2060, hoje)).isFalse();
        assertThat(CartaoUtil.cvvValido("123", "VISA")).isTrue();
        assertThat(CartaoUtil.cvvValido("1234", "VISA")).isFalse();
        assertThat(CartaoUtil.cvvValido("1234", "AMEX")).isTrue();
    }

    // ---------------------------------------------------------------- parcelamento

    @Test
    void parcelamentoSemJurosEComJurosPelaTabelaPrice() {
        var sem = Parcelamento.calcular(new BigDecimal("300.00"), 3, 3, new BigDecimal("1.99"));
        assertThat(sem.semJuros()).isTrue();
        assertThat(sem.valorParcela()).isEqualByComparingTo("100.00");
        assertThat(sem.total()).isEqualByComparingTo("300.00");

        // PMT = 1000 * 0.0199 * 1.0199^6 / (1.0199^6 - 1) ≈ 178,47
        var com = Parcelamento.calcular(new BigDecimal("1000.00"), 6, 3, new BigDecimal("1.99"));
        assertThat(com.semJuros()).isFalse();
        assertThat(com.valorParcela()).isBetween(new BigDecimal("178.30"), new BigDecimal("178.60"));
        assertThat(com.total()).isEqualByComparingTo(com.valorParcela().multiply(BigDecimal.valueOf(6)));
        assertThat(com.juros()).isEqualByComparingTo(com.total().subtract(new BigDecimal("1000.00")));
    }

    @Test
    void parcelaMinimaELimiteDeParcelas() {
        List<Parcelamento.Opcao> o = Parcelamento.opcoes(new BigDecimal("30.00"), 12, 3, new BigDecimal("1.99"), new BigDecimal("10.00"));
        assertThat(o).extracting(Parcelamento.Opcao::parcelas).containsExactly(1, 2, 3);
        assertThat(Parcelamento.opcoes(new BigDecimal("5000"), 5, 3, new BigDecimal("1.99"), new BigDecimal("5"))).hasSize(5);
    }

    // ---------------------------------------------------------------- antifraude

    private Antifraude.Avaliacao avaliar(String valor, String email, String cpf, int parcelas, long recusas) {
        return Antifraude.avaliar(new Antifraude.Contexto(new BigDecimal(valor), new BigDecimal("3000"), new BigDecimal("15000"),
                email, cpf, parcelas, recusas));
    }

    @Test
    void antifraudePorRegras() {
        assertThat(avaliar("100", "a@gmail.com", "52998224725", 1, 0).decisao()).isEqualTo(Antifraude.Decisao.APROVAR);
        assertThat(avaliar("3500", "a@gmail.com", null, 1, 0).decisao()).isEqualTo(Antifraude.Decisao.ANALISAR);
        assertThat(avaliar("20000", "a@gmail.com", null, 1, 0).decisao()).isEqualTo(Antifraude.Decisao.RECUSAR);
        assertThat(avaliar("100", "x@mailinator.com", null, 1, 0).score()).isEqualTo(30);
        assertThat(avaliar("100", "a@gmail.com", null, 1, 3).decisao()).as("3 recusas seguidas").isEqualTo(Antifraude.Decisao.RECUSAR);
        assertThat(avaliar("100", "x@mailinator.com", "11111111111", 1, 0).decisao()).as("descartável + CPF inválido")
                .isEqualTo(Antifraude.Decisao.ANALISAR);
        assertThat(avaliar("100", "a@gmail.com", "52998224725", 1, 0).motivos()).isEmpty();
    }

    // ---------------------------------------------------------------- máquina de estados

    @Test
    void maquinaDeEstadosDoPagamento() {
        assertThat(SituacaoPagamento.PENDENTE.podeIrPara(SituacaoPagamento.APROVADO)).isTrue();
        assertThat(SituacaoPagamento.EXPIRADO.podeIrPara(SituacaoPagamento.APROVADO)).as("PIX pago depois de expirar").isTrue();
        assertThat(SituacaoPagamento.EXPIRADO.podeIrPara(SituacaoPagamento.RECUSADO)).isFalse();
        assertThat(SituacaoPagamento.APROVADO.podeIrPara(SituacaoPagamento.REEMBOLSADO)).isTrue();
        assertThat(SituacaoPagamento.APROVADO.podeIrPara(SituacaoPagamento.PENDENTE)).isFalse();
        for (SituacaoPagamento final_ : List.of(SituacaoPagamento.RECUSADO, SituacaoPagamento.CANCELADO, SituacaoPagamento.REEMBOLSADO)) {
            assertThat(final_.destinos()).isEmpty();
        }
        var p = br.com.cactusdigital.erp.loja.entity.PagamentoPedido.builder().valor(BigDecimal.TEN).build();
        p.transitar(SituacaoPagamento.APROVADO);
        assertThat(p.getDataAprovacao()).isNotNull();
        assertThatThrownBy(() -> p.transitar(SituacaoPagamento.RECUSADO)).isInstanceOf(IllegalStateException.class);
    }
}
