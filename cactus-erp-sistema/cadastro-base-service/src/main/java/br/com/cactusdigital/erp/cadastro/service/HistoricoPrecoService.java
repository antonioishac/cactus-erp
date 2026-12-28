package br.com.cactusdigital.erp.cadastro.service;

import br.com.cactusdigital.erp.cadastro.dto.PrecoHistoricoResponse;
import br.com.cactusdigital.erp.cadastro.entity.ProdutoPrecoHistorico;
import br.com.cactusdigital.erp.cadastro.repository.ProdutoPrecoHistoricoRepository;
import java.math.BigDecimal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class HistoricoPrecoService {

    private final ProdutoPrecoHistoricoRepository repository;

    /** Só grava quando o preço de venda muda de fato. */
    @Transactional
    public void registrar(Long produtoId, BigDecimal anterior, BigDecimal novo, String origem) {
        boolean igual = anterior == null ? novo == null : novo != null && anterior.compareTo(novo) == 0;
        if (!igual) {
            repository.save(ProdutoPrecoHistorico.builder()
                    .produtoId(produtoId).precoAnterior(anterior).precoNovo(novo).origem(origem).build());
        }
    }

    @Transactional(readOnly = true)
    public List<PrecoHistoricoResponse> listar(Long produtoId) {
        return repository.findTop100ByProdutoIdOrderByIdDesc(produtoId).stream()
                .map(h -> new PrecoHistoricoResponse(h.getId(), h.getPrecoAnterior(), h.getPrecoNovo(), h.getOrigem(),
                        h.getCriadoPor(), h.getDataCriacao()))
                .toList();
    }
}
