package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import com.fincatto.documentofiscal.DFUnidadeFederativa;
import com.fincatto.documentofiscal.nfe.NFeConfig;
import com.fincatto.documentofiscal.nfe.classes.distribuicao.NFDistribuicaoIntRetorno;
import com.fincatto.documentofiscal.nfe.webservices.distribuicao.WSDistribuicaoNFe;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Distribuição DF-e direto no Ambiente Nacional, pela {@code wmixvideo/nfe} ({@code WSFacade.consultarDistribuicaoDFe}).
 * A biblioteca monta o distDFeInt, valida contra o XSD e envia; aqui só se descompacta e interpreta o retorno.
 */
@Component
class SefazDistribuicaoDfe implements DistribuicaoDfe {

    private final NfeConfigFactory configFactory;
    private final ExecutorWsFacade executor;

    SefazDistribuicaoDfe(NfeConfigFactory configFactory, ExecutorWsFacade executor) {
        this.configFactory = configFactory;
        this.executor = executor;
    }

    @Override
    public RetornoDistribuicaoDfe consultarPorUltimoNsu(AmbienteFiscal ambiente, EmpresaFiscalDTO interessado,
                                                        EmpresaConfiguracaoFiscalDTO configuracao, String ultimoNsu) {
        return consultar(ambiente, interessado, configuracao, "distNSU " + ultimoNsu, null, null, ultimoNsu);
    }

    @Override
    public RetornoDistribuicaoDfe consultarPorNsu(AmbienteFiscal ambiente, EmpresaFiscalDTO interessado,
                                                  EmpresaConfiguracaoFiscalDTO configuracao, String nsu) {
        return consultar(ambiente, interessado, configuracao, "consNSU " + nsu, null, nsu, null);
    }

    @Override
    public RetornoDistribuicaoDfe consultarPorChave(AmbienteFiscal ambiente, EmpresaFiscalDTO interessado,
                                                    EmpresaConfiguracaoFiscalDTO configuracao, String chaveAcesso) {
        return consultar(ambiente, interessado, configuracao, "consChNFe", chaveAcesso, null, null);
    }

    private RetornoDistribuicaoDfe consultar(AmbienteFiscal ambiente, EmpresaFiscalDTO interessado, EmpresaConfiguracaoFiscalDTO configuracao,
                                             String referencia, String chave, String nsu, String ultimoNsu) {
        NFeConfig config = configFactory.criar(ambiente, interessado, configuracao);
        String cnpj = interessado.cnpj() == null ? "" : interessado.cnpj().replaceAll("\\D", "");
        DFUnidadeFederativa uf = DFUnidadeFederativa.valueOfCodigo(interessado.uf());
        NFDistribuicaoIntRetorno retorno = executor.executar(config, "DF-e " + referencia,
                facade -> facade.consultarDistribuicaoDFe(cnpj, uf, chave, nsu, ultimoNsu));
        return interpretar(retorno);
    }

    static RetornoDistribuicaoDfe interpretar(NFDistribuicaoIntRetorno retorno) {
        List<DocumentoDistribuido> documentos = new ArrayList<>();
        if (retorno.getLote() != null && retorno.getLote().getDocZip() != null) {
            retorno.getLote().getDocZip().forEach(doc -> {
                try {
                    documentos.add(new DocumentoDistribuido(doc.getNsu(), doc.getSchema(), WSDistribuicaoNFe.decodeGZipToXml(doc.getValue())));
                } catch (Exception ex) {
                    // Sem avançar o NSU: o documento ilegível seria perdido para sempre.
                    throw new IllegalStateException("docZip do NSU " + doc.getNsu() + " ilegível: " + ex.getMessage(), ex);
                }
            });
        }
        return new RetornoDistribuicaoDfe(retorno.getCodigoStatusReposta(), retorno.getMotivo(),
                retorno.getUltimoNSU(), retorno.getMaximoNSU(), documentos);
    }
}
