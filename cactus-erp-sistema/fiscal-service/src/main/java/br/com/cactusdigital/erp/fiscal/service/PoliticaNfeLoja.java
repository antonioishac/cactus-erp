package br.com.cactusdigital.erp.fiscal.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Venda online interestadual em NF-e 55 no lugar da NFC-e. Desligada até o contador decidir. */
@Component
public class PoliticaNfeLoja {

    private final boolean nfeInterestadual;

    public PoliticaNfeLoja(@Value("${cactus.fiscal.loja.nfe-interestadual:false}") boolean nfeInterestadual) {
        this.nfeInterestadual = nfeInterestadual;
    }

    public boolean nfeInterestadual() {
        return nfeInterestadual;
    }
}
