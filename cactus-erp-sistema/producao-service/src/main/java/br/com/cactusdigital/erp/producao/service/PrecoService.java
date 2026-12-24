package br.com.cactusdigital.erp.producao.service;

import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.producao.client.ProdutoCatalogo;
import br.com.cactusdigital.erp.producao.dto.CustoResponse;
import br.com.cactusdigital.erp.producao.dto.PrecoResponse;
import br.com.cactusdigital.erp.producao.entity.PerfilPreco;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Só sugere: o preço do produto muda no cadastro-base, com a permissão e a confirmação do próprio usuário. */
@Service
@RequiredArgsConstructor
public class PrecoService {

    private final CustoService custoService;
    private final FichaTecnicaService fichaService;
    private final PerfilPrecoService perfilService;
    private final ProdutoCatalogo catalogo;

    @Transactional(readOnly = true)
    public PrecoResponse calcular(Long fichaId, Long perfilId) {
        PerfilPreco perfil = perfilService.entidade(perfilId);
        if (!perfil.getEmpresaId().equals(fichaService.entidade(fichaId).getEmpresaId())) {
            throw NotFoundException.of("Perfil de preço", perfilId);
        }
        CustoResponse custo = custoService.calcular(fichaId, null);
        BigDecimal atual = catalogo.buscar(custo.produtoId()).valorVenda();
        boolean temPreco = atual != null && atual.signum() > 0;
        BigDecimal sugerido = custo.completo()
                ? CalculoPreco.sugerido(custo.custoUnitario(), perfil.deducoesPercentual(), perfil.getLucroPercentual())
                : null;
        BigDecimal diferenca = sugerido != null && temPreco ? sugerido.subtract(atual) : null;
        BigDecimal margem = custo.completo() && temPreco
                ? CalculoPreco.margem(atual, custo.custoUnitario(), perfil.deducoesPercentual())
                : null;
        return new PrecoResponse(fichaId, custo.produtoId(), perfilId, custo.custoUnitario(), custo.completo(), custo.semCusto(),
                sugerido, atual, diferenca, margem, perfil.getLucroPercentual());
    }
}
