package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.PlanoAssinatura;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record LojaRequest(
        @NotBlank @Size(max = 120) String nome,
        @Size(max = 150) String razaoSocial,
        @Size(max = 14) String cnpj,
        /** FK solta pro Empresa do cadastro-base-service — necessária pra emitir NFC-e dos pedidos desta loja, ver Javadoc de {@code Loja}. */
        Long empresaId,
        @NotBlank @Size(max = 60) @Pattern(regexp = "^[a-z0-9-]+$", message = "deve conter só letras minúsculas, números e hífen") String subdominio,
        @Email @Size(max = 120) String emailContato,
        @Size(max = 20) String telefone,
        PlanoAssinatura planoAssinatura,
        /** Subtotal a partir do qual os serviços de frete do provedor saem grátis (opcional). */
        @jakarta.validation.constraints.DecimalMin("0") java.math.BigDecimal freteGratisAcima,
        /** Padrões de embalagem para o frete (item sem peso/dimensões no produto e na variante). */
        @jakarta.validation.constraints.DecimalMin("0.001") @jakarta.validation.constraints.DecimalMax("99999") java.math.BigDecimal pesoPadraoKg,
        @jakarta.validation.constraints.DecimalMin("0.1") @jakarta.validation.constraints.DecimalMax("999") java.math.BigDecimal comprimentoPadraoCm,
        @jakarta.validation.constraints.DecimalMin("0.1") @jakarta.validation.constraints.DecimalMax("999") java.math.BigDecimal larguraPadraoCm,
        @jakarta.validation.constraints.DecimalMin("0.1") @jakarta.validation.constraints.DecimalMax("999") java.math.BigDecimal alturaPadraoCm,
        @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "use o formato #rrggbb") String corPrimaria) {
}
