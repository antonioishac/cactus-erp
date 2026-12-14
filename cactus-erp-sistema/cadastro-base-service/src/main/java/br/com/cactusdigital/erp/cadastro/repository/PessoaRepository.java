package br.com.cactusdigital.erp.cadastro.repository;

import br.com.cactusdigital.erp.cadastro.entity.Pessoa;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PessoaRepository extends JpaRepository<Pessoa, Long> {

    @Query("SELECT p.pessoa FROM PessoaFisica p WHERE p.cpf = :cpf")
    Optional<Pessoa> buscarPorCpf(@Param("cpf") String cpf);

    @Query("SELECT p.pessoa FROM PessoaJuridica p WHERE p.cnpj = :cnpj")
    Optional<Pessoa> buscarPorCnpj(@Param("cnpj") String cnpj);
}
