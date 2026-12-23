package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.TipoManifestacao;

/** Porta de saída da manifestação do destinatário (eventos 2102xx, Ambiente Nacional). */
public interface ManifestacaoDestinatario {

    /**
     * Envia o evento. {@code justificativa} só é usada na operação não realizada (210240). {@code homologado=true}
     * quando a SEFAZ registrou o evento (cStat 135) ou já o tinha (573, duplicidade).
     */
    RetornoEventoSefaz manifestar(AmbienteFiscal ambiente, EmpresaFiscalDTO destinatario, EmpresaConfiguracaoFiscalDTO configuracao,
                                  String chaveAcesso, TipoManifestacao tipo, String justificativa);
}
