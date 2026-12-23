package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;

/**
 * Porta de saída da distribuição DF-e (NFeDistribuicaoDFe, Ambiente Nacional). Não decide nada sobre frequência de
 * consulta: quem chama (DistribuicaoDfeService) é responsável por respeitar o intervalo mínimo e o último NSU.
 * Rejeição volta como {@link RetornoDistribuicaoDfe} com o cStat; falha de comunicação lança
 * {@link FalhaComunicacaoSefazException}; certificado/ambiente lançam
 * {@link br.com.cactusdigital.erp.common.exception.BusinessException}.
 */
public interface DistribuicaoDfe {

    /** distNSU: documentos a partir do {@code ultimoNsu} (exclusive). */
    RetornoDistribuicaoDfe consultarPorUltimoNsu(AmbienteFiscal ambiente, EmpresaFiscalDTO interessado,
                                                 EmpresaConfiguracaoFiscalDTO configuracao, String ultimoNsu);

    /** consNSU: um NSU específico. */
    RetornoDistribuicaoDfe consultarPorNsu(AmbienteFiscal ambiente, EmpresaFiscalDTO interessado,
                                           EmpresaConfiguracaoFiscalDTO configuracao, String nsu);

    /** consChNFe: uma NF-e pela chave de acesso. */
    RetornoDistribuicaoDfe consultarPorChave(AmbienteFiscal ambiente, EmpresaFiscalDTO interessado,
                                             EmpresaConfiguracaoFiscalDTO configuracao, String chaveAcesso);
}
