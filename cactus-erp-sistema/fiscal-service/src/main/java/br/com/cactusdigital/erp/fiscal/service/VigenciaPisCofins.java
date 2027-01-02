package br.com.cactusdigital.erp.fiscal.service;

import java.time.LocalDate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Fim do PIS/Cofins. A EC 132/2023 e o art. 542 da LC 214/2025 os extinguiam em 01/01/2027, mas o acordo homologado
 * no STF nas ADIs 8.053/8.071 (21/12/2026, ainda sujeito a referendo do Plenário) adiou a CBS para 01/03/2027 e
 * manteve PIS/Cofins até 28/02 (comunicado conjunto RFB/CGIBS de 23/12/2026). Configurável em
 * {@code cactus.fiscal.fim-pis-cofins} (primeira data de emissão SEM PIS/Cofins) caso o Plenário decida diferente.
 */
@Component
public class VigenciaPisCofins {

    public static final String FIM_PADRAO = "2027-03-01";

    private final LocalDate fim;

    public VigenciaPisCofins(@Value("${cactus.fiscal.fim-pis-cofins:" + FIM_PADRAO + "}") String fim) {
        this.fim = LocalDate.parse(fim);
    }

    public static VigenciaPisCofins padrao() {
        return new VigenciaPisCofins(FIM_PADRAO);
    }

    /** {@code true} enquanto a data de emissão ainda está sujeita a PIS/Cofins. */
    public boolean vigente(LocalDate emissao) {
        return emissao.isBefore(fim);
    }
}
