package br.com.cactusdigital.erp.loja.frete;

import java.math.BigDecimal;
import java.util.List;

/**
 * Porta para cotação de frete (Melhor Envio, Correios, tabela própria...). Hoje só existe o
 * {@link SimuladorProvedorFrete}. A retirada na loja não passa pelo provedor — é tratada em {@code FreteService}.
 */
public interface ProvedorFrete {

    /** Identificador do provedor (configurado em {@code cactus.loja.frete.provedor}). */
    String nome();

    List<OpcaoFrete> cotar(String cepDestino, BigDecimal pesoKgTotal, BigDecimal valorDeclarado);

    /**
     * Cotação por volumes (peso e dimensões reais dos itens). O padrão reduz a um peso único — o cobrável (maior entre
     * real e cubado) somado dos volumes — e delega a {@link #cotar}; provedores que cotam por caixa (Melhor Envio) sobrescrevem.
     */
    default List<OpcaoFrete> cotarVolumes(String cepDestino, List<VolumeFrete> volumes) {
        BigDecimal peso = volumes.stream().map(VolumeFrete::pesoCobravelKg).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal valor = volumes.stream().map(VolumeFrete::valorDeclarado).reduce(BigDecimal.ZERO, BigDecimal::add);
        return cotar(cepDestino, peso, valor);
    }

    /**
     * @param servico código estável do serviço (ex.: {@code ECONOMICO}); é o que o checkout envia de volta
     */
    record OpcaoFrete(String servico, String nome, BigDecimal valor, int prazoDias) {
    }
}
