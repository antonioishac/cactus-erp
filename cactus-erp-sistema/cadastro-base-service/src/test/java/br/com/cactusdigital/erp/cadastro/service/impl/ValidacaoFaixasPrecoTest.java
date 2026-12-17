package br.com.cactusdigital.erp.cadastro.service.impl;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactusdigital.erp.cadastro.dto.ProdutoFaixaPrecoDTO;
import br.com.cactusdigital.erp.cadastro.entity.Produto;
import br.com.cactusdigital.erp.cadastro.exception.CadastroErrorCode;
import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Regras das faixas de preço por quantidade que o PDV pressupõe ao recalcular o preço. */
class ValidacaoFaixasPrecoTest {

    private static Produto produto() {
        return Produto.builder().valorVenda(new BigDecimal("10.00")).build();
    }

    private static ProdutoFaixaPrecoDTO faixa(String qtd, String valor, LocalDate ini, LocalDate fim, Situacao s) {
        return new ProdutoFaixaPrecoDTO(new BigDecimal(qtd), new BigDecimal(valor), "ATACADO", ini, fim, s);
    }

    private static CadastroErrorCode codigo(Throwable t) {
        return (CadastroErrorCode) ((BusinessException) t).getErrorCode();
    }

    @Test
    void faixasCoerentesPassam() {
        assertThatCode(() -> ProdutoServiceImpl.validarFaixasPreco(produto(), List.of(
                faixa("5", "9.00", null, null, Situacao.ATIVO),
                faixa("10", "8.00", null, null, Situacao.ATIVO),
                faixa("1", "7.00", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), Situacao.ATIVO))))
                .doesNotThrowAnyException();
        assertThatCode(() -> ProdutoServiceImpl.validarFaixasPreco(produto(), null)).doesNotThrowAnyException();
    }

    @Test
    void mesmaQuantidadeComVigenciasSeparadasPassaMasCruzadaNao() {
        var janeiro = faixa("1", "9.00", LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31), Situacao.ATIVO);
        var fevereiro = faixa("1", "9.00", LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 28), Situacao.ATIVO);
        assertThatCode(() -> ProdutoServiceImpl.validarFaixasPreco(produto(), List.of(janeiro, fevereiro))).doesNotThrowAnyException();

        var sempre = faixa("1", "9.00", null, null, Situacao.ATIVO);
        assertThatThrownBy(() -> ProdutoServiceImpl.validarFaixasPreco(produto(), List.of(janeiro, sempre)))
                .satisfies(t -> org.assertj.core.api.Assertions.assertThat(codigo(t)).isEqualTo(CadastroErrorCode.FAIXA_PRECO_DUPLICADA));
    }

    @Test
    void faixaInativaNaoConta() {
        assertThatCode(() -> ProdutoServiceImpl.validarFaixasPreco(produto(), List.of(
                faixa("5", "9.00", null, null, Situacao.ATIVO),
                faixa("5", "99.00", null, null, Situacao.INATIVO)))).doesNotThrowAnyException();
    }

    @Test
    void vigenciaInvertidaEFaixaMaisCaraQueOVarejoSaoRecusadas() {
        assertThatThrownBy(() -> ProdutoServiceImpl.validarFaixasPreco(produto(), List.of(
                faixa("1", "9.00", LocalDate.of(2026, 12, 31), LocalDate.of(2026, 12, 1), Situacao.ATIVO))))
                .satisfies(t -> org.assertj.core.api.Assertions.assertThat(codigo(t)).isEqualTo(CadastroErrorCode.FAIXA_PRECO_VIGENCIA_INVALIDA));
        assertThatThrownBy(() -> ProdutoServiceImpl.validarFaixasPreco(produto(), List.of(
                faixa("5", "10.01", null, null, Situacao.ATIVO))))
                .satisfies(t -> org.assertj.core.api.Assertions.assertThat(codigo(t)).isEqualTo(CadastroErrorCode.FAIXA_PRECO_ACIMA_DO_VAREJO));
    }
}
