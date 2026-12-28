package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.estoque.dto.IndicadoresEstoqueBaseResponse;
import br.com.cactusdigital.erp.estoque.dto.IndicadoresEstoqueBaseResponse.InventarioBase;
import br.com.cactusdigital.erp.estoque.dto.IndicadoresEstoqueBaseResponse.ItemBase;
import br.com.cactusdigital.erp.estoque.dto.IndicadoresEstoqueBaseResponse.PerdaBase;
import br.com.cactusdigital.erp.estoque.entity.InventarioFisico;
import br.com.cactusdigital.erp.estoque.entity.InventarioFisicoItem;
import br.com.cactusdigital.erp.estoque.entity.SituacaoInventario;
import br.com.cactusdigital.erp.estoque.entity.TipoMovimentoEstoque;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Monta, em consultas diretas (sem N+1 por depósito), a base dos indicadores de estoque de uma empresa. Respeita o
 * escopo da empresa do token; só depósitos ativos; limita inventários e movimentos e sinaliza {@code truncado}.
 */
@Service
@RequiredArgsConstructor
public class IndicadoresEstoqueBaseService {

    static final int LIMITE_INVENTARIOS = 1_000;
    static final int LIMITE_MOVIMENTOS = 50_000;

    private final EntityManager em;

    @Transactional(readOnly = true)
    public IndicadoresEstoqueBaseResponse montar(Long empresaId, Instant de) {
        EscopoEmpresa.exigir(empresaId);
        List<Long> depositos = em.createQuery(
                        "SELECT d.id FROM Deposito d WHERE d.empresaId = :e AND d.situacao = :s ORDER BY d.id", Long.class)
                .setParameter("e", empresaId).setParameter("s", Situacao.ATIVO).getResultList();
        if (depositos.isEmpty()) {
            return new IndicadoresEstoqueBaseResponse(List.of(), List.of(), List.of(), false);
        }

        List<Long> idsInventarios = em.createQuery("""
                        SELECT i.id FROM InventarioFisico i
                        WHERE i.empresaId = :e AND i.deposito.id IN :depositos
                          AND i.situacao = :situacao AND i.dataFechamento >= :de
                        ORDER BY i.dataFechamento DESC""", Long.class)
                .setParameter("e", empresaId).setParameter("depositos", depositos)
                .setParameter("situacao", SituacaoInventario.FINALIZADO).setParameter("de", de)
                .setMaxResults(LIMITE_INVENTARIOS + 1).getResultList();
        boolean truncado = idsInventarios.size() > LIMITE_INVENTARIOS;
        List<InventarioBase> inventarios = idsInventarios.isEmpty() ? List.of() : em.createQuery(
                        "SELECT DISTINCT i FROM InventarioFisico i LEFT JOIN FETCH i.itens WHERE i.id IN :ids",
                        InventarioFisico.class)
                .setParameter("ids", idsInventarios.stream().limit(LIMITE_INVENTARIOS).toList()).getResultList()
                .stream().map(IndicadoresEstoqueBaseService::inventario).toList();

        List<Object[]> linhas = em.createQuery("""
                        SELECT m.quantidade, m.custoUnitario, m.dataMovimento FROM EstoqueMovimento m
                        WHERE m.deposito.id IN :depositos AND m.tipoMovimento = :perda AND m.dataMovimento >= :de
                        ORDER BY m.dataMovimento DESC""", Object[].class)
                .setParameter("depositos", depositos).setParameter("perda", TipoMovimentoEstoque.PERDA)
                .setParameter("de", de).setMaxResults(LIMITE_MOVIMENTOS + 1).getResultList();
        truncado |= linhas.size() > LIMITE_MOVIMENTOS;
        List<PerdaBase> perdas = linhas.stream().limit(LIMITE_MOVIMENTOS)
                .map(l -> new PerdaBase((BigDecimal) l[0], (BigDecimal) l[1], (Instant) l[2]))
                .toList();

        return new IndicadoresEstoqueBaseResponse(depositos, inventarios, perdas, truncado);
    }

    private static InventarioBase inventario(InventarioFisico inventario) {
        List<ItemBase> itens = inventario.getItens().stream().map(IndicadoresEstoqueBaseService::item).toList();
        return new InventarioBase(inventario.getSituacao().name(), inventario.getDataFechamento(), itens);
    }

    private static ItemBase item(InventarioFisicoItem item) {
        return new ItemBase(item.getQuantidadeContada(), item.getQuantidadeDivergencia());
    }
}
