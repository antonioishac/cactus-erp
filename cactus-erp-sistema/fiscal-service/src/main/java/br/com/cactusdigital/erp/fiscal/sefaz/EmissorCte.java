package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.fiscal.client.dto.ClienteFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.entity.CteCabecalho;

/**
 * Porta de saída do CT-e (modelo 57). Duas implementações atrás de {@code cactus.fiscal.cte.provedor}:
 * {@link SefazEmissorCte} (padrão, biblioteca Java direto na SEFAZ) e {@link AcbrEmissorCte} (fallback via ACBr
 * Monitor). Ambas aplicam a trava somente-homologação antes de qualquer trabalho. Só autorização: cancelamento de
 * CT-e continua fora de escopo.
 *
 * <p>Erro: documento inválido/ambiente recusado → {@code BusinessException} (nada enviado); transmissão sem resposta
 * utilizável → {@link FalhaComunicacaoSefazException}.</p>
 */
public interface EmissorCte {

    RetornoCte autorizar(CteCabecalho cte, EmpresaFiscalDTO emitente, ClienteFiscalDTO destinatario,
                         ClienteFiscalDTO transportadora, EmpresaConfiguracaoFiscalDTO configuracao);
}
