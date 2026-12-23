package br.com.cactusdigital.erp.fiscal.sefaz;

/** Resultado interpretado da autorização de um CT-e — o serviço de domínio nunca vê classes da biblioteca nem texto do ACBr. */
public record RetornoCte(Resultado resultado, String chaveAcesso, String protocolo, String codigoStatus, String motivo) {

    public enum Resultado {
        AUTORIZADO,
        REJEITADO
    }
}
