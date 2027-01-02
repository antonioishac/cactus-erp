package br.com.cactusdigital.erp.cadastro.service;

import java.util.Locale;
import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.text.Documento;
import br.com.cactusdigital.erp.cadastro.exception.CadastroErrorCode;
import java.util.function.Predicate;
import br.com.cactusdigital.erp.cadastro.repository.PessoaRepository;
import lombok.RequiredArgsConstructor;
import br.com.cactusdigital.erp.cadastro.dto.ContatoDTO;
import br.com.cactusdigital.erp.cadastro.dto.EnderecoDTO;
import br.com.cactusdigital.erp.cadastro.dto.TelefoneDTO;
import br.com.cactusdigital.erp.cadastro.entity.Contato;
import br.com.cactusdigital.erp.cadastro.entity.Endereco;
import br.com.cactusdigital.erp.cadastro.entity.Pessoa;
import br.com.cactusdigital.erp.cadastro.entity.PessoaFisica;
import br.com.cactusdigital.erp.cadastro.entity.PessoaJuridica;
import br.com.cactusdigital.erp.cadastro.entity.Telefone;
import br.com.cactusdigital.erp.cadastro.entity.TipoPessoa;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Monta/atualiza o agregado {@link Pessoa} (especialização Física/Jurídica + listas de
 * endereço/contato/telefone) — extraído pra ser reaproveitado por qualquer serviço que
 * tenha uma {@code Pessoa} por trás ({@code ClienteService}, {@code ColaboradorService},
 * e futuramente {@code FornecedorService}), em vez de duplicar essa lógica em cada um.
 */
@Component
@RequiredArgsConstructor
public class PessoaAssembler {

    private final PessoaRepository repository;

    /**
     * Pessoa para um papel novo (cliente, fornecedor, colaborador ou transportadora). Se o CPF/CNPJ já existe, é a
     * mesma pessoa: o nome passa a ser o informado, campos em branco não apagam nada e só entram os endereços,
     * contatos e telefones que ainda não havia. Papel repetido continua barrado pela chave única.
     */
    public Pessoa paraNovoPapel(
            String nome, TipoPessoa tipoPessoa, String email,
            String cpf, String rg, LocalDate dataNascimento,
            String cnpj, String nomeFantasia, String inscricaoEstadual, String inscricaoMunicipal,
            List<EnderecoDTO> enderecos, List<ContatoDTO> contatos, List<TelefoneDTO> telefones) {
        String documento = Documento.normalizar(tipoPessoa == TipoPessoa.FISICA ? cpf : cnpj);
        Pessoa existente = documento == null || documento.isBlank() ? null
                : (tipoPessoa == TipoPessoa.FISICA ? repository.buscarPorCpf(documento) : repository.buscarPorCnpj(documento))
                        .orElse(null);
        Pessoa pessoa = existente != null ? existente
                : Pessoa.builder().tipoPessoa(tipoPessoa).situacao(Situacao.ATIVO).build();
        pessoa.setNome(nome);
        pessoa.setEmail(preferir(email, pessoa.getEmail()));

        PessoaFisica fisica = pessoa.getPessoaFisica();
        PessoaJuridica juridica = pessoa.getPessoaJuridica();
        aplicarEspecializacao(pessoa, tipoPessoa, cpf,
                fisica == null ? rg : preferir(rg, fisica.getRg()),
                fisica == null || dataNascimento != null ? dataNascimento : fisica.getDataNascimento(),
                cnpj,
                juridica == null ? nomeFantasia : preferir(nomeFantasia, juridica.getNomeFantasia()),
                tipoPessoa == TipoPessoa.FISICA
                        ? preferir(inscricaoEstadual, fisica == null ? null : fisica.getInscricaoEstadual())
                        : preferir(inscricaoEstadual, juridica == null ? null : juridica.getInscricaoEstadual()),
                juridica == null ? inscricaoMunicipal : preferir(inscricaoMunicipal, juridica.getInscricaoMunicipal()));

        if (existente == null) {
            substituirListas(pessoa, enderecos, contatos, telefones);
        } else {
            acrescentarListas(pessoa, enderecos, contatos, telefones);
        }
        return pessoa;
    }

    private void acrescentarListas(Pessoa pessoa, List<EnderecoDTO> enderecos, List<ContatoDTO> contatos,
            List<TelefoneDTO> telefones) {
        Pessoa informado = Pessoa.builder().build();
        substituirListas(informado, enderecos, contatos, telefones);

        boolean temEndereco = pessoa.getEnderecos().stream().anyMatch(Endereco::isPrincipal);
        for (Endereco novo : informado.getEnderecos()) {
            if (pessoa.getEnderecos().stream().noneMatch(e -> chave(e).equals(chave(novo)))) {
                novo.setPessoa(pessoa);
                novo.setPrincipal(novo.isPrincipal() && !temEndereco);
                pessoa.getEnderecos().add(novo);
            }
        }
        boolean temContato = pessoa.getContatos().stream().anyMatch(Contato::isPrincipal);
        for (Contato novo : informado.getContatos()) {
            if (pessoa.getContatos().stream()
                    .noneMatch(c -> c.getTipoContato() == novo.getTipoContato() && texto(c.getValor()).equals(texto(novo.getValor())))) {
                novo.setPessoa(pessoa);
                novo.setPrincipal(novo.isPrincipal() && !temContato);
                pessoa.getContatos().add(novo);
            }
        }
        boolean temTelefone = pessoa.getTelefones().stream().anyMatch(Telefone::isPrincipal);
        for (Telefone novo : informado.getTelefones()) {
            if (pessoa.getTelefones().stream()
                    .noneMatch(t -> t.getTipoTelefone() == novo.getTipoTelefone() && texto(t.getNumero()).equals(texto(novo.getNumero())))) {
                novo.setPessoa(pessoa);
                novo.setPrincipal(novo.isPrincipal() && !temTelefone);
                pessoa.getTelefones().add(novo);
            }
        }
    }

    private static String chave(Endereco e) {
        return String.join("|", texto(e.getCep()), texto(e.getLogradouro()), texto(e.getNumero()), texto(e.getComplemento()));
    }

    private static String texto(String valor) {
        return valor == null ? "" : valor.trim().toLowerCase(Locale.ROOT);
    }

    private static String preferir(String novo, String atual) {
        return novo == null || novo.isBlank() ? atual : novo;
    }

    public void aplicarEspecializacao(
            Pessoa pessoa, TipoPessoa tipoPessoa,
            String cpf, String rg, LocalDate dataNascimento,
            String cnpj, String nomeFantasia, String inscricaoEstadual, String inscricaoMunicipal) {
        if (tipoPessoa == TipoPessoa.FISICA) {
            PessoaFisica pessoaFisica = pessoa.getPessoaFisica() != null ? pessoa.getPessoaFisica() : new PessoaFisica();
            pessoaFisica.setPessoa(pessoa);
            pessoaFisica.setCpf(conferido(cpf, pessoaFisica.getCpf(), Documento::cpfValido,
                    CadastroErrorCode.PESSOA_CPF_INVALIDO));
            pessoaFisica.setRg(rg);
            pessoaFisica.setInscricaoEstadual(inscricaoEstadual);
            pessoaFisica.setDataNascimento(dataNascimento);
            pessoa.setPessoaFisica(pessoaFisica);
        } else {
            PessoaJuridica pessoaJuridica = pessoa.getPessoaJuridica() != null ? pessoa.getPessoaJuridica() : new PessoaJuridica();
            pessoaJuridica.setPessoa(pessoa);
            pessoaJuridica.setCnpj(conferido(cnpj, pessoaJuridica.getCnpj(), Documento::cnpjValido,
                    CadastroErrorCode.PESSOA_CNPJ_INVALIDO));
            pessoaJuridica.setNomeFantasia(nomeFantasia);
            pessoaJuridica.setInscricaoEstadual(inscricaoEstadual);
            pessoaJuridica.setInscricaoMunicipal(inscricaoMunicipal);
            pessoa.setPessoaJuridica(pessoaJuridica);
        }
    }

    /** Só o documento novo ou alterado é validado: o cadastro legado/migrado continua editável como está. */
    public static String conferido(String informado, String atual, Predicate<String> valido, CadastroErrorCode erro) {
        if (informado == null || informado.isBlank() || informado.equals(atual)) {
            return informado;
        }
        String documento = Documento.normalizar(informado);
        if (!documento.equals(Documento.normalizar(atual)) && !valido.test(documento)) {
            throw new BusinessException(erro);
        }
        return documento;
    }

    /**
     * Substitui o conteúdo das coleções sem trocar a referência da lista — necessário
     * pra {@code orphanRemoval=true} funcionar (Hibernate rastreia a MESMA coleção
     * gerenciada; reatribuir pra uma {@code List} nova quebra esse rastreamento).
     */
    public void substituirListas(Pessoa pessoa, List<EnderecoDTO> enderecos, List<ContatoDTO> contatos, List<TelefoneDTO> telefones) {
        pessoa.getEnderecos().clear();
        for (EnderecoDTO dto : enderecos != null ? enderecos : List.<EnderecoDTO>of()) {
            pessoa.getEnderecos().add(Endereco.builder()
                    .pessoa(pessoa)
                    .logradouro(dto.logradouro())
                    .numero(dto.numero())
                    .complemento(dto.complemento())
                    .bairro(dto.bairro())
                    .cep(dto.cep())
                    .municipio(dto.municipio())
                    .uf(dto.uf())
                    .codigoIbgeMunicipio(dto.codigoIbgeMunicipio())
                    .codigoIbgeUf(dto.codigoIbgeUf())
                    .principal(dto.principal())
                    .entrega(dto.entrega())
                    .cobranca(dto.cobranca())
                    .correspondencia(dto.correspondencia())
                    .build());
        }

        pessoa.getContatos().clear();
        for (ContatoDTO dto : contatos != null ? contatos : List.<ContatoDTO>of()) {
            pessoa.getContatos().add(Contato.builder()
                    .pessoa(pessoa)
                    .tipoContato(dto.tipoContato())
                    .valor(dto.valor())
                    .principal(dto.principal())
                    .build());
        }

        pessoa.getTelefones().clear();
        for (TelefoneDTO dto : telefones != null ? telefones : List.<TelefoneDTO>of()) {
            pessoa.getTelefones().add(Telefone.builder()
                    .pessoa(pessoa)
                    .tipoTelefone(dto.tipoTelefone())
                    .numero(dto.numero())
                    .principal(dto.principal())
                    .build());
        }
    }
}
