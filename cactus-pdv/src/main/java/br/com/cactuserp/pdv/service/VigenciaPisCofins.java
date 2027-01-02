package br.com.cactuserp.pdv.service;

/**
 * Primeira data sem PIS/Cofins. A EC 132/2023 os extinguia em 2027, mas o acordo homologado no STF (ADIs 8.053/8.071;
 * comunicado conjunto RFB/CGIBS de 23/12/2026) os mantém até 28/02/2027. Mesma regra do fiscal-service do ERP;
 * configurável em {@code cactus.pdv.fiscal.fim-pis-cofins}.
 */
public final class VigenciaPisCofins {

    public static final String FIM_PADRAO = "2027-03-01";

    private VigenciaPisCofins() {
    }
}
