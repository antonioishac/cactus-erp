package br.com.cactusdigital.erp.bi.controller;

import br.com.cactusdigital.erp.bi.dto.CanalVenda;
import br.com.cactusdigital.erp.bi.dto.FaturamentoComparativoResponse;
import br.com.cactusdigital.erp.bi.dto.FaturamentoDimensaoResponse;
import br.com.cactusdigital.erp.bi.dto.MargemDiariaResponse;
import br.com.cactusdigital.erp.bi.entity.DimensaoFaturamento;
import br.com.cactusdigital.erp.bi.service.FaturamentoDimensaoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import br.com.cactusdigital.erp.common.report.PermissaoCusto;
import java.time.LocalDate;
import java.util.List;
import org.springframework.security.core.Authentication;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Faturamento por vendedor / produto / forma de pagamento e comparativo com o período anterior.
 * Dados do último ETL (janela móvel de dias, ver {@code cactus.bi.faturamento.janela-dias}). */
@Tag(name = "Faturamento", description = "Ranking de faturamento por vendedor, produto e forma de pagamento + comparativo com o período anterior")
@RestController
@RequestMapping("/api/v1/indicadores/faturamento")
@RequiredArgsConstructor
public class FaturamentoDimensaoController {

    private static final String DESCRICAO_RANKING = "Ranking paginado (maior valor primeiro). Default: mês atual até hoje. "
            + "Com comparar=true traz também o período imediatamente anterior de mesma duração, com variação absoluta e percentual "
            + "(percentual nulo quando o anterior é zero).";

    private final FaturamentoDimensaoService service;

    @Operation(summary = "Faturamento por vendedor", description = DESCRICAO_RANKING
            + " B2B: vendedor da venda; PDV: operador de caixa.")
    @ApiResponse(responseCode = "200", description = "Ranking de vendedores")
    @GetMapping("/por-vendedor")
    @PreAuthorize("hasAuthority('BI_CONSULTAR')")
    public FaturamentoDimensaoResponse porVendedor(
            @RequestParam(required = false) LocalDate dataInicio, @RequestParam(required = false) LocalDate dataFim,
            @RequestParam(required = false) Long empresaId, @RequestParam(required = false) CanalVenda canal,
            @RequestParam(defaultValue = "false") boolean comparar, Pageable pageable, Authentication autenticacao) {
        return ranking(DimensaoFaturamento.VENDEDOR, dataInicio, dataFim, empresaId, canal, comparar, PermissaoCusto.podeVer(autenticacao), pageable);
    }

    @Operation(summary = "Faturamento por produto", description = DESCRICAO_RANKING
            + " Itens não cancelados; no PDV, líquido de devolução.")
    @ApiResponse(responseCode = "200", description = "Ranking de produtos")
    @GetMapping("/por-produto")
    @PreAuthorize("hasAuthority('BI_CONSULTAR')")
    public FaturamentoDimensaoResponse porProduto(
            @RequestParam(required = false) LocalDate dataInicio, @RequestParam(required = false) LocalDate dataFim,
            @RequestParam(required = false) Long empresaId, @RequestParam(required = false) CanalVenda canal,
            @RequestParam(defaultValue = "false") boolean comparar, Pageable pageable, Authentication autenticacao) {
        return ranking(DimensaoFaturamento.PRODUTO, dataInicio, dataFim, empresaId, canal, comparar, PermissaoCusto.podeVer(autenticacao), pageable);
    }

    @Operation(summary = "Faturamento por forma de pagamento", description = DESCRICAO_RANKING
            + " B2B: condição de pagamento da venda; PDV: pagamentos não estornados (quantidade = pagamentos).")
    @ApiResponse(responseCode = "200", description = "Ranking de formas de pagamento")
    @GetMapping("/por-forma-pagamento")
    @PreAuthorize("hasAuthority('BI_CONSULTAR')")
    public FaturamentoDimensaoResponse porFormaPagamento(
            @RequestParam(required = false) LocalDate dataInicio, @RequestParam(required = false) LocalDate dataFim,
            @RequestParam(required = false) Long empresaId, @RequestParam(required = false) CanalVenda canal,
            @RequestParam(defaultValue = "false") boolean comparar, Pageable pageable, Authentication autenticacao) {
        return ranking(DimensaoFaturamento.FORMA_PAGAMENTO, dataInicio, dataFim, empresaId, canal, comparar, PermissaoCusto.podeVer(autenticacao), pageable);
    }

    @Operation(summary = "Comparativo de faturamento com o período anterior",
            description = "Totais e série diária do período e do imediatamente anterior (mesma duração), com variação absoluta e "
                    + "percentual de vendas, bruto, líquido e ticket médio. Default: mês atual até hoje")
    @ApiResponse(responseCode = "200", description = "Período atual, anterior e variações")
    @GetMapping("/comparativo")
    @PreAuthorize("hasAuthority('BI_CONSULTAR')")
    public FaturamentoComparativoResponse comparativo(
            @RequestParam(required = false) LocalDate dataInicio, @RequestParam(required = false) LocalDate dataFim,
            @RequestParam(required = false) Long empresaId, @RequestParam(required = false) CanalVenda canal) {
        return service.comparativo(inicioOuPadrao(dataInicio), fimOuPadrao(dataFim), empresaId, canal);
    }

    @Operation(summary = "Margem bruta por dia", description = "Custo do dia da venda (movimento de estoque), só sobre itens com "
            + "custo conhecido. Exige CUSTO_CONSULTAR. Default: mês atual até hoje")
    @ApiResponse(responseCode = "200", description = "Uma linha por dia")
    @GetMapping("/margem-diaria")
    @PreAuthorize("hasAuthority('BI_CONSULTAR') and hasAuthority('CUSTO_CONSULTAR')")
    public List<MargemDiariaResponse> margemDiaria(
            @RequestParam(required = false) LocalDate dataInicio, @RequestParam(required = false) LocalDate dataFim,
            @RequestParam(required = false) Long empresaId, @RequestParam(required = false) CanalVenda canal) {
        return service.margemDiaria(inicioOuPadrao(dataInicio), fimOuPadrao(dataFim), empresaId, canal);
    }

    private FaturamentoDimensaoResponse ranking(DimensaoFaturamento dimensao, LocalDate dataInicio, LocalDate dataFim,
                                                Long empresaId, CanalVenda canal, boolean comparar, boolean comCusto,
                                                Pageable pageable) {
        return service.ranking(dimensao, inicioOuPadrao(dataInicio), fimOuPadrao(dataFim), empresaId, canal, comparar, comCusto, pageable);
    }

    private LocalDate inicioOuPadrao(LocalDate dataInicio) {
        return dataInicio != null ? dataInicio : LocalDate.now().withDayOfMonth(1);
    }

    private LocalDate fimOuPadrao(LocalDate dataFim) {
        return dataFim != null ? dataFim : LocalDate.now();
    }
}
