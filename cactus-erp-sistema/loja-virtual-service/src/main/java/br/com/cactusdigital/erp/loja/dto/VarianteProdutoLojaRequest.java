package br.com.cactusdigital.erp.loja.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/** {@code valoresAtributos} precisa cobrir todo {@code AtributoCategoria.obrigatorio=true} com {@code geraVariacao=true} da categoria do produto — validado em {@code VarianteProdutoLojaService#criar}. */
public record VarianteProdutoLojaRequest(
        @NotBlank @Size(max = 50) String sku,
        @Size(max = 20) String gtin,
        @NotNull @DecimalMin(value = "0.000001") BigDecimal precoVenda,
        BigDecimal precoPromocional,
        BigDecimal estoqueQuantidade,
        @jakarta.validation.constraints.DecimalMin("0.001") @jakarta.validation.constraints.DecimalMax("99999") java.math.BigDecimal pesoKg,
        @jakarta.validation.constraints.DecimalMin("0.1") @jakarta.validation.constraints.DecimalMax("999") java.math.BigDecimal comprimentoCm,
        @jakarta.validation.constraints.DecimalMin("0.1") @jakarta.validation.constraints.DecimalMax("999") java.math.BigDecimal larguraCm,
        @jakarta.validation.constraints.DecimalMin("0.1") @jakarta.validation.constraints.DecimalMax("999") java.math.BigDecimal alturaCm,
        @Size(max = 8) String ncm,
        @Size(max = 3) String csosn,
        @Valid List<ValorAtributoRequest> valoresAtributos) {
}
