package br.com.cactusdigital.erp.cadastro.service;

import br.com.cactusdigital.erp.cadastro.dto.ReajustePrecoRequest;
import br.com.cactusdigital.erp.cadastro.dto.ReajustePrecoResponse;
import br.com.cactusdigital.erp.cadastro.entity.Produto;
import br.com.cactusdigital.erp.cadastro.exception.CadastroErrorCode;
import br.com.cactusdigital.erp.cadastro.repository.ProdutoRepository;
import br.com.cactusdigital.erp.cadastro.specification.ProdutoSpecifications;
import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class ReajustePrecoService {

    private static final int LIMITE = 2000;
    private static final int AMOSTRA = 200;

    private final ProdutoRepository repository;
    private final HistoricoPrecoService historico;

    @Transactional
    public ReajustePrecoResponse reajustar(ReajustePrecoRequest request) {
        boolean semFiltro = !StringUtils.hasText(request.nome())
                && request.produtoSubgrupoId() == null && request.produtoMarcaId() == null;
        if (semFiltro && !request.todosOsProdutos()) {
            throw new BusinessException(CadastroErrorCode.REAJUSTE_PRECO_INVALIDO,
                    "Informe um filtro ou confirme que o reajuste vale para todos os produtos");
        }
        var pagina = repository.findAll(ProdutoSpecifications.comFiltros(request.nome(), null, null,
                request.produtoSubgrupoId(), request.produtoMarcaId(), Situacao.ATIVO),
                PageRequest.of(0, LIMITE, Sort.by("nome")));
        if (pagina.getTotalElements() > LIMITE) {
            throw new BusinessException(CadastroErrorCode.REAJUSTE_PRECO_INVALIDO,
                    "O filtro alcança " + pagina.getTotalElements() + " produtos; o limite é " + LIMITE + ". Restrinja o filtro");
        }
        Instant agora = Instant.now();
        List<ReajustePrecoResponse.Item> itens = new ArrayList<>();
        int total = 0;
        for (Produto produto : pagina) {
            BigDecimal atual = produto.getValorVenda();
            if (atual == null || atual.signum() <= 0) {
                continue;
            }
            BigDecimal novo = novoPreco(atual, request.percentual(), request.centavos());
            if (novo.signum() <= 0 || novo.compareTo(atual) == 0) {
                continue;
            }
            total++;
            if (itens.size() < AMOSTRA) {
                itens.add(new ReajustePrecoResponse.Item(produto.getId(), produto.getNome(), atual, novo));
            }
            if (!request.simular()) {
                historico.registrar(produto.getId(), atual, novo, "REAJUSTE");
                produto.setValorVenda(novo);
                produto.setDataAtualizacao(agora);
            }
        }
        return new ReajustePrecoResponse(total, !request.simular(), itens);
    }

    static BigDecimal novoPreco(BigDecimal atual, BigDecimal percentual, Integer centavos) {
        BigDecimal novo = atual.multiply(BigDecimal.ONE.add(percentual.movePointLeft(2))).setScale(2, RoundingMode.HALF_UP);
        if (centavos == null) {
            return novo;
        }
        BigDecimal comFinal = novo.setScale(0, RoundingMode.DOWN).add(BigDecimal.valueOf(centavos, 2));
        return comFinal.compareTo(novo) < 0 ? comFinal.add(BigDecimal.ONE) : comFinal;
    }
}
