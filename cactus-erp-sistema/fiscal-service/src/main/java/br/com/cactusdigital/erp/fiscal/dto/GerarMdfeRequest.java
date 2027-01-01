package br.com.cactusdigital.erp.fiscal.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Agrupa N CT-e já {@code AUTORIZADA} da MESMA empresa numa viagem. Carga (valor/peso),
 * município de carregamento (= município do emitente) e municípios de descarga (= endereço
 * do destinatário de cada CT-e) são derivados — aqui só o que é da viagem em si
 * (veículo/condutor/data), que nenhum CT-e carrega.
 */
public record GerarMdfeRequest(
        @NotNull Long empresaId,
        @NotEmpty List<@NotNull Long> cteIds,
        @NotNull @Size(min = 7, max = 7) String veiculoPlaca,
        @Size(min = 2, max = 2) String veiculoUf,
        @Size(max = 11) String veiculoRenavam,
        @NotNull BigDecimal veiculoTaraKg,
        BigDecimal veiculoCapacidadeKg,
        @NotNull @Size(max = 60) String condutorNome,
        @NotNull @Pattern(regexp = "\\d{11}", message = "CPF do condutor deve ter 11 dígitos") String condutorCpf,
        /** {@code null} = usa o RNTRC do primeiro CT-e vinculado. */
        @Size(max = 8) String rntrc,
        /** {@code null} = data de geração do MDF-e. */
        LocalDate dataInicioViagem,
        @NotNull @Valid Seguro seguro,
        @NotNull @Valid ProdutoPredominante produto,
        @NotNull @Pattern(regexp = "\\d{12}", message = "CIOT deve ter 12 dígitos") String ciot,
        /** {@code null} = CNPJ do emitente. */
        @Pattern(regexp = "\\d{11}|\\d{14}", message = "CNPJ/CPF do responsável pelo CIOT inválido") String ciotResponsavelDocumento,
        /** Obrigatório quando o manifesto tem um único CT-e (carga lotação). */
        @Valid Pagamento pagamento,
        /** tpRod: 01 truck, 02 toco, 03 cavalo mecânico, 04 VAN, 05 utilitário, 06 outros ({@code null} = 06). */
        @Pattern(regexp = "0[1-6]", message = "Tipo de rodado deve ir de 01 a 06") String tipoRodado,
        /** tpCar: 00 não aplicável, 01 aberta, 02 fechada/baú, 03 graneleira, 04 porta-contêiner, 05 sider ({@code null} = 02). */
        @Pattern(regexp = "0[0-5]", message = "Tipo de carroceria deve ir de 00 a 05") String tipoCarroceria) {

    public enum ResponsavelSeguro {
        EMITENTE, CONTRATANTE
    }

    public record Seguro(
            @NotNull ResponsavelSeguro responsavel,
            @NotBlank @Size(min = 2, max = 30) String seguradoraNome,
            @NotNull @Pattern(regexp = "\\d{14}", message = "CNPJ da seguradora deve ter 14 dígitos") String seguradoraCnpj,
            @NotBlank @Size(max = 20) String apolice,
            @NotBlank @Size(max = 40) String averbacao) {
    }

    public record ProdutoPredominante(
            @NotNull @Pattern(regexp = "0[1-9]|1[01]", message = "Tipo de carga deve ir de 01 a 11") String tipoCarga,
            @NotBlank @Size(min = 2, max = 120) String descricao,
            @Pattern(regexp = "\\d{8}", message = "NCM deve ter 8 dígitos") String ncm) {
    }

    /** Conta de recebimento do frete: PIX, ou banco e agência, ou CNPJ da instituição de pagamento (IPEF). */
    public record Pagamento(
            @Size(max = 60) String pix,
            @Size(max = 5) String banco,
            @Size(max = 10) String agencia,
            @Pattern(regexp = "\\d{14}", message = "CNPJ da IPEF deve ter 14 dígitos") String ipefCnpj) {
    }
}
