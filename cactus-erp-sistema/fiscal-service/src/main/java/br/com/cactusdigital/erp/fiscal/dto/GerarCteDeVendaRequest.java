package br.com.cactusdigital.erp.fiscal.dto;

import br.com.cactusdigital.erp.fiscal.entity.TipoTomadorCte;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * A venda precisa ter frete definido ({@code VendaFrete}, com transportadora) — a
 * carga/destinatário/CIF-FOB já vêm da venda, aqui só o que é específico do serviço de
 * transporte em si (o {@code fiscal-service} não conhece preço de frete).
 */
public record GerarCteDeVendaRequest(
        @NotNull TipoTomadorCte tomador,
        @NotNull @DecimalMin(value = "0.000001") BigDecimal valorTotalServico,
        BigDecimal aliquotaIcms,
        @Size(max = 60) String produtoPredominante,
        String observacoesGerais,
        /** 0-Não; 1-Sim. Default "0" (carga fracionada) quando não informado. */
        @Size(max = 1) String indicadorLotacao,
        LocalDate dataPrevistaEntrega,
        String ciot,
        @Valid List<GerarCteComponenteRequest> componentes,
        /** Documentos transportados (infDoc). Vazio: usa a NF-e AUTORIZADA da própria venda, se existir. */
        @Valid List<GerarCteDocumentoRequest> documentos,
        /** Clientes do cadastro. Obrigatório quando o tomador for EXPEDIDOR. */
        Long expedidorClienteId,
        /** Obrigatório quando o tomador for RECEBEDOR. */
        Long recebedorClienteId,
        /** Só (e obrigatório) com tomador OUTROS. */
        Long tomadorClienteId,
        @Valid GerarCteCobrancaRequest cobranca,
        /** DIFAL (interestadual a não contribuinte, regime normal): alíquota interna da UF de término. */
        @DecimalMin("0") @DecimalMax("99.99") BigDecimal aliquotaInternaUfFim,
        /** DIFAL: FCP da UF de término; 0 se não houver. */
        @DecimalMin("0") @DecimalMax("10") BigDecimal percentualFcpUfFim) {
}
