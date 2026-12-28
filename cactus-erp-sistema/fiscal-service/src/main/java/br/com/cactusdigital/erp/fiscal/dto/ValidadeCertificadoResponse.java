package br.com.cactusdigital.erp.fiscal.dto;

import java.time.LocalDate;

/** {@code validoAte} e {@code diasRestantes} só existem para A1 aberto com sucesso. */
public record ValidadeCertificadoResponse(Situacao situacao, LocalDate validoAte, Long diasRestantes) {

    public enum Situacao { VALIDO, VENCE_EM_BREVE, VENCIDO, A3_NAO_VERIFICADO, NAO_CONFIGURADO, ILEGIVEL }
}
