package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.fiscal.client.VendaClient;
import br.com.cactusdigital.erp.fiscal.client.dto.CondicaoPagamentoClienteDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.VendaClienteDTO;
import br.com.cactusdigital.erp.fiscal.entity.DuplicataNfe;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Duplicatas da NF-e de uma venda a prazo, pela mesma divisão que o vendas-service usa para gerar as contas a receber
 * (valor igual por parcela, vencimento = data da venda + dias, a última absorve o resto), aqui em centavos. Venda à
 * vista (todas as parcelas com 0 dia) não tem fatura.
 */
@Service
@RequiredArgsConstructor
class FaturaNfeService {

    private final VendaClient vendaClient;

    List<DuplicataNfe> duplicatas(VendaClienteDTO venda) {
        if (venda == null || venda.condicoesPagamentoId() == null || venda.dataVenda() == null || venda.valorTotal() == null) {
            return List.of();
        }
        CondicaoPagamentoClienteDTO condicao = vendaClient.buscarCondicaoPagamento(venda.condicoesPagamentoId());
        if (condicao == null || condicao.parcelas() == null
                || condicao.parcelas().stream().noneMatch(p -> p.dias() != null && p.dias() > 0)) {
            return List.of();
        }
        List<CondicaoPagamentoClienteDTO.Parcela> parcelas = condicao.parcelas().stream()
                .sorted(Comparator.comparing(CondicaoPagamentoClienteDTO.Parcela::parcela))
                .toList();
        BigDecimal total = venda.valorTotal().setScale(2, RoundingMode.HALF_UP);
        BigDecimal cota = total.divide(BigDecimal.valueOf(parcelas.size()), 2, RoundingMode.DOWN);
        List<DuplicataNfe> duplicatas = new ArrayList<>();
        for (int i = 0; i < parcelas.size(); i++) {
            BigDecimal valor = i == parcelas.size() - 1 ? total.subtract(cota.multiply(BigDecimal.valueOf(i))) : cota;
            Integer dias = parcelas.get(i).dias();
            duplicatas.add(new DuplicataNfe(String.format("%03d", i + 1),
                    venda.dataVenda().plusDays(dias == null ? 0 : dias), valor));
        }
        return duplicatas;
    }
}
