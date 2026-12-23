package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.entity.MdfeCabecalho;

/**
 * Porta de saída do MDF-e (modelo 58). Duas implementações atrás da propriedade {@code cactus.fiscal.mdfe.provedor}:
 * {@link SefazEmissorMdfe} (padrão, biblioteca Java direto na SEFAZ) e {@link AcbrEmissorMdfe} (fallback via ACBr
 * Monitor). Ambas aplicam a trava somente-homologação antes de qualquer trabalho.
 *
 * <p>Convenção de erro: documento inválido/ambiente recusado → {@code BusinessException} (nada foi enviado);
 * transmissão sem resposta utilizável → {@link FalhaComunicacaoSefazException}.</p>
 */
public interface EmissorMdfe {

    RetornoMdfe autorizar(MdfeCabecalho mdfe, EmpresaFiscalDTO emitente, EmpresaConfiguracaoFiscalDTO configuracao);

    /** Evento 110112. {@code homologado=false} quando a SEFAZ não registrou o evento (cStat diferente de 135). */
    RetornoEventoSefaz encerrar(MdfeCabecalho mdfe, EmpresaFiscalDTO emitente, EmpresaConfiguracaoFiscalDTO configuracao);

    /** Evento 110111. */
    RetornoEventoSefaz cancelar(MdfeCabecalho mdfe, EmpresaFiscalDTO emitente, EmpresaConfiguracaoFiscalDTO configuracao);
}
