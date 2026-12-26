package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.estoque.dto.CurvaAbcItemResponse;
import br.com.cactusdigital.erp.estoque.dto.InventarioFisicoAbrirRequest;
import br.com.cactusdigital.erp.estoque.entity.SaldoEstoque;
import br.com.cactusdigital.erp.estoque.repository.InventarioFisicoItemRepository;
import br.com.cactusdigital.erp.estoque.repository.SaldoEnderecoRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Recorta os saldos de um inventário cíclico: curva ABC (saídas dos últimos 90 dias; sem saída = C),
 * endereços e "não contado há N dias". O filtro por endereço escolhe os produtos; a contagem de cada um
 * continua sendo o total no depósito, porque o ajuste é do saldo do depósito.
 */
@Component
@RequiredArgsConstructor
public class SelecaoContagemCiclica {

    static final int DIAS_CURVA = 90;

    private final CurvaAbcService curvaAbcService;
    private final SaldoEnderecoRepository saldoEnderecoRepository;
    private final InventarioFisicoItemRepository itemRepository;

    public List<SaldoEstoque> filtrar(List<SaldoEstoque> saldos, InventarioFisicoAbrirRequest request) {
        List<SaldoEstoque> resultado = saldos;
        if (request.classes() != null && !request.classes().isEmpty()) {
            var classePorProduto = curvaAbcService.calcular(request.depositoId(), DIAS_CURVA).stream()
                    .collect(Collectors.toMap(CurvaAbcItemResponse::produtoId, CurvaAbcItemResponse::classificacao));
            resultado = resultado.stream()
                    .filter(s -> request.classes().contains(classePorProduto.getOrDefault(s.getProdutoId(), "C")))
                    .toList();
        }
        if (request.enderecoIds() != null && !request.enderecoIds().isEmpty()) {
            Set<Long> nosEnderecos = saldoEnderecoRepository.findByEnderecoDepositoId(request.depositoId()).stream()
                    .filter(s -> request.enderecoIds().contains(s.getEndereco().getId()))
                    .map(s -> s.getProdutoId())
                    .collect(Collectors.toSet());
            resultado = resultado.stream().filter(s -> nosEnderecos.contains(s.getProdutoId())).toList();
        }
        if (request.semContagemHaDias() != null) {
            Set<Long> recentes = itemRepository.produtosContadosDesde(request.depositoId(),
                    Instant.now().minus(request.semContagemHaDias(), ChronoUnit.DAYS));
            resultado = resultado.stream().filter(s -> !recentes.contains(s.getProdutoId())).toList();
        }
        return resultado;
    }
}
