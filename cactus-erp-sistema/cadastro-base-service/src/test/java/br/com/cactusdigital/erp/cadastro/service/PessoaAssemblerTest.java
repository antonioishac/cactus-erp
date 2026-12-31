package br.com.cactusdigital.erp.cadastro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import br.com.cactusdigital.erp.cadastro.entity.Pessoa;
import br.com.cactusdigital.erp.cadastro.entity.TipoPessoa;
import br.com.cactusdigital.erp.cadastro.mapper.ClienteMapperImpl;
import br.com.cactusdigital.erp.cadastro.repository.PessoaRepository;
import java.util.List;
import org.junit.jupiter.api.Test;

class PessoaAssemblerTest {

    private final PessoaAssembler assembler = new PessoaAssembler(mock(PessoaRepository.class));

    /** Produtor rural: a IE informada com CPF era descartada e a NF-e saía como não contribuinte. */
    @Test
    void inscricaoEstadualDePessoaFisicaEGravadaEDevolvida() {
        Pessoa pessoa = assembler.paraNovoPapel("Produtor de Teste", TipoPessoa.FISICA, null, "31415926590", null, null,
                null, null, "111111111111", null, List.of(), List.of(), List.of());

        assertThat(pessoa.getPessoaFisica().getInscricaoEstadual()).isEqualTo("111111111111");
        assertThat(new ClienteMapperImpl().inscricaoEstadual(pessoa)).isEqualTo("111111111111");
    }
}
