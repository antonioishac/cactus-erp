package br.com.cactuserp.pdv.repository;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PesquisaProdutoRepositoryTest {

    @Test
    void palavrasViramPrefixoObrigatorio() {
        assertThat(PesquisaProdutoRepository.montarBooleanoFulltext("Arroz prem")).isEqualTo("+arroz* +prem*");
    }

    @Test
    void palavrasCurtasSaoDescartadasENenhumaLongaDevolveNullParaCairNoLike() {
        assertThat(PesquisaProdutoRepository.montarBooleanoFulltext("arroz 5 kg")).isEqualTo("+arroz*");
        assertThat(PesquisaProdutoRepository.montarBooleanoFulltext("5 kg")).isNull();
        assertThat(PesquisaProdutoRepository.montarBooleanoFulltext("  ")).isNull();
    }

    @Test
    void operadoresDoModoBooleanoDigitadosNaoViramSintaxe() {
        assertThat(PesquisaProdutoRepository.montarBooleanoFulltext("-arroz +(feijao) \"cafe\" @x* ~leite"))
                .isEqualTo("+arroz* +feijao* +cafe* +leite*");
    }

    @Test
    void acentosENumerosSaoMantidos() {
        assertThat(PesquisaProdutoRepository.montarBooleanoFulltext("Orgânico 500ml")).isEqualTo("+orgânico* +500ml*");
    }
}
