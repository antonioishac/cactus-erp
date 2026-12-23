package br.com.cactusdigital.erp.fiscal.client.dto;

import java.math.BigDecimal;

/**
 * Espelha {@code ClassificacaoTributariaIbsCbsResponse} do cadastro-base-service (limite de serviço).
 *
 * @param tributacaoRegular {@code ind_gTribRegular} do cClassTrib: exige o grupo {@code gTribRegular} (UB68-10) e
 *        zera as alíquotas do grupo principal (UB26-20/UB56-10, exceção 1)
 * @param aceitaNfe {@code IndNfe}: o cClassTrib pode ser usado em NF-e (modelo 55)
 */
public record ClassificacaoIbsCbsDTO(
        String codigo,
        String cst,
        boolean exigeGrupoTributacao,
        boolean reducaoAliquota,
        BigDecimal percentualReducaoIbs,
        BigDecimal percentualReducaoCbs,
        String motivoNaoSuportada,
        boolean tributacaoRegular,
        boolean aceitaNfe) {

    /** Classificação comum (sem tributação regular, aceita em NF-e) — o caso dos CST 000/011/200/400/410. */
    public ClassificacaoIbsCbsDTO(String codigo, String cst, boolean exigeGrupoTributacao, boolean reducaoAliquota,
            BigDecimal percentualReducaoIbs, BigDecimal percentualReducaoCbs, String motivoNaoSuportada) {
        this(codigo, cst, exigeGrupoTributacao, reducaoAliquota, percentualReducaoIbs, percentualReducaoCbs, motivoNaoSuportada, false, true);
    }
}
