package br.com.cactusdigital.erp.agentes.byok;

import br.com.cactusdigital.erp.agentes.entity.ProvedorIa;

/** Credencial já aberta, só em memória e só pelo tempo de uma chamada. A chave não aparece no {@code toString}. */
public record DadosCredencial(ProvedorIa provedor, String urlBase, String modelo, String chave) {

    @Override
    public String toString() {
        return "DadosCredencial[provedor=" + provedor + ", modelo=" + modelo + ", chave=<oculta>]";
    }
}
