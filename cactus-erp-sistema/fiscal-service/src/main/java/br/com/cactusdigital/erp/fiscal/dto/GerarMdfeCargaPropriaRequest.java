package br.com.cactusdigital.erp.fiscal.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * MDF-e de carga própria (tpEmit=2) a partir de NF-e AUTORIZADAS da mesma empresa. Valor, municípios e produto
 * predominante saem das notas; aqui só o que é da viagem. Sem seguro, CIOT, contratante nem pagamento de frete: não há
 * serviço de transporte contratado.
 */
public record GerarMdfeCargaPropriaRequest(
        @NotNull Long empresaId,
        @NotEmpty List<@NotNull Long> nfeIds,
        @NotNull @Pattern(regexp = "[A-Z0-9]{7}", message = "Placa com 7 caracteres, sem hífen") String veiculoPlaca,
        @Size(min = 2, max = 2) String veiculoUf,
        @Size(max = 11) String veiculoRenavam,
        @NotNull @Positive BigDecimal veiculoTaraKg,
        BigDecimal veiculoCapacidadeKg,
        /** tpRod; 03 (cavalo mecânico) exige reboque, não suportado ({@code null} = 06). */
        @Pattern(regexp = "0[12456]", message = "Tipo de rodado inválido (cavalo mecânico exige reboque, não suportado)") String tipoRodado,
        @Pattern(regexp = "0[0-5]", message = "Tipo de carroceria deve ir de 00 a 05") String tipoCarroceria,
        @NotNull @Size(min = 2, max = 60) String condutorNome,
        @NotNull @Pattern(regexp = "\\d{11}", message = "CPF do condutor deve ter 11 dígitos") String condutorCpf,
        /** Opcional na carga própria. */
        @Pattern(regexp = "\\d{8}", message = "RNTRC deve ter 8 dígitos") String rntrc,
        /** {@code null} = data de geração do MDF-e. */
        LocalDate dataInicioViagem,
        /** {@code null} = soma do peso bruto informado nas NF-e. */
        @Positive BigDecimal pesoBrutoKg,
        /** Campos em branco saem da NF-e: item de maior valor; tipo de carga 05 (carga geral). */
        @Valid Produto produto) {

    public record Produto(
            @Pattern(regexp = "0[1-9]|1[01]", message = "Tipo de carga deve ir de 01 a 11") String tipoCarga,
            @Size(min = 2, max = 120) String descricao,
            @Pattern(regexp = "\\d{8}", message = "NCM deve ter 8 dígitos") String ncm) {
    }
}
