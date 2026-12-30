package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.EtapaDelivery;
import br.com.cactusdigital.erp.loja.entity.FormaPagamentoLoja;
import br.com.cactusdigital.erp.loja.entity.SituacaoPedido;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class EntregadorDtos {

    private EntregadorDtos() {}

    public record Request(Long lojaId, @NotBlank @Size(max = 100) String nome, @Size(max = 20) String telefone, Boolean ativo) {}

    public record Response(Long id, Long lojaId, String nome, String telefone, boolean ativo, Instant linkExpiraEm) {}

    public record LinkRequest(@Min(1) @Max(720) Integer horas) {}

    /** O token só é devolvido aqui, na geração. */
    public record Link(String token, Instant expiraEm) {}

    /** {@code entregadorId} nulo remove a atribuição. */
    public record AtribuirRequest(Long entregadorId) {}

    public record Atribuicao(Long entregadorId, String entregadorNome) {}

    public record Item(String nome, BigDecimal quantidade, List<String> opcoes, String observacao) {}

    public record Entrega(Long pedidoId, SituacaoPedido situacao, EtapaDelivery etapa, String cliente, String telefone,
            String endereco, FormaPagamentoLoja formaPagamento, BigDecimal valorTotal, BigDecimal trocoPara, List<Item> itens) {}

    public record Painel(String entregador, String loja, List<Entrega> entregas) {}

    public record EntregarRequest(@NotBlank @Size(max = 4) String codigo) {}

    public record LinhaAcerto(Long pedidoId, Instant entregueEm, FormaPagamentoLoja formaPagamento, BigDecimal taxa,
            BigDecimal dinheiro) {}

    /** {@code saldo} positivo: o entregador devolve à loja; negativo: a loja paga o entregador. */
    public record Acerto(List<LinhaAcerto> pedidos, BigDecimal totalTaxas, BigDecimal totalDinheiro, BigDecimal saldo) {}

    /** {@code contaBancariaId}: onde o dinheiro entrou; sem ela o título segue em aberto no financeiro. */
    public record FecharAcertoRequest(@NotEmpty List<Long> pedidoIds, Long contaBancariaId, Long contaTaxaId) {}
}
