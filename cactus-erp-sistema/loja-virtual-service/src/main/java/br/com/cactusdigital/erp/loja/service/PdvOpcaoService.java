package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.security.EscopoEmpresa;
import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.loja.dto.GrupoOpcaoDto;
import br.com.cactusdigital.erp.loja.repository.PdvOpcaoRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Opções do delivery indexadas pelo produto do ERP (só variantes ligadas ao cadastro). */
@Service
@RequiredArgsConstructor
public class PdvOpcaoService {

    public record OpcoesProduto(Long produtoErpId, List<GrupoOpcaoDto> grupos) {
    }

    private final PdvOpcaoRepository repository;
    private final OpcaoProdutoService opcoes;

    @Transactional(readOnly = true)
    public List<OpcoesProduto> daFilial(Long empresaId) {
        EscopoEmpresa.exigir(empresaId);
        Map<Long, Long> produtoLojaPorErp = new LinkedHashMap<>();
        for (var v : repository.vinculos(empresaId, Situacao.ATIVO)) {
            produtoLojaPorErp.putIfAbsent(v.getProdutoErpId(), v.getProdutoLojaId());
        }
        return produtoLojaPorErp.entrySet().stream()
                .map(e -> new OpcoesProduto(e.getKey(), opcoes.publicas(e.getValue())))
                .filter(o -> !o.grupos().isEmpty())
                .toList();
    }
}
