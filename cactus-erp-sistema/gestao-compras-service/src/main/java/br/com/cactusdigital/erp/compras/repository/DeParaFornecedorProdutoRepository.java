package br.com.cactusdigital.erp.compras.repository;

import br.com.cactusdigital.erp.compras.entity.DeParaFornecedorProduto;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeParaFornecedorProdutoRepository extends JpaRepository<DeParaFornecedorProduto, Long> {

    Optional<DeParaFornecedorProduto> findByFornecedorIdAndCodigoFornecedorAndUnidadeFornecedor(
            Long fornecedorId, String codigoFornecedor, String unidadeFornecedor);

    Page<DeParaFornecedorProduto> findByFornecedorId(Long fornecedorId, Pageable pageable);
}
