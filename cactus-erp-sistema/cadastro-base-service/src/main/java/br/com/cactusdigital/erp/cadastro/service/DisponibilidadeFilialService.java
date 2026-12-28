package br.com.cactusdigital.erp.cadastro.service;

import br.com.cactusdigital.erp.cadastro.dto.DisponibilidadeFilialDTO;
import br.com.cactusdigital.erp.cadastro.entity.Produto;
import br.com.cactusdigital.erp.cadastro.repository.ProdutoRepository;
import br.com.cactusdigital.erp.common.security.EscopoEmpresa;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Disponibilidade do produto por filial. O cadastro de produto é global; só as exceções são gravadas, então
 * sem registro o produto está disponível. Usuário do ERP só lê e altera a empresa ativa do token.
 */
@Service
@RequiredArgsConstructor
public class DisponibilidadeFilialService {

    private final JdbcClient jdbc;
    private final ProdutoRepository produtoRepository;

    @Transactional(readOnly = true)
    public DisponibilidadeFilialDTO consultar(Long produtoId, Long empresaId) {
        EscopoEmpresa.exigir(empresaId);
        buscarProduto(produtoId);
        return new DisponibilidadeFilialDTO(empresaId, indisponiveis(empresaId, List.of(produtoId)).isEmpty());
    }

    /** Carimba o produto para o PDV da filial puxar a mudança pelo cursor de alteração. */
    @Transactional
    public DisponibilidadeFilialDTO definir(Long produtoId, DisponibilidadeFilialDTO pedido) {
        EscopoEmpresa.exigir(pedido.empresaId());
        Produto produto = buscarProduto(produtoId);
        // o "ON DUPLICATE KEY" sem efeito torna a marcação idempotente sem esconder erro de FK
        String sql = pedido.disponivel()
                ? "DELETE FROM produto_filial_indisponivel WHERE empresa_id = :empresa AND produto_id = :produto"
                : "INSERT INTO produto_filial_indisponivel (empresa_id, produto_id) VALUES (:empresa, :produto) "
                        + "ON DUPLICATE KEY UPDATE produto_id = produto_id";
        jdbc.sql(sql).param("empresa", pedido.empresaId()).param("produto", produtoId).update();
        produto.setDataAtualizacao(Instant.now());
        return pedido;
    }

    /** Dentre os ids informados, os que a filial não vende. */
    @Transactional(readOnly = true)
    public List<Long> indisponiveis(Long empresaId, List<Long> produtoIds) {
        EscopoEmpresa.exigir(empresaId);
        if (produtoIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("SELECT produto_id FROM produto_filial_indisponivel "
                        + "WHERE empresa_id = :empresa AND produto_id IN (:ids)")
                .param("empresa", empresaId).param("ids", produtoIds)
                .query(Long.class).list();
    }

    private Produto buscarProduto(Long id) {
        return produtoRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Produto não encontrado"));
    }
}
