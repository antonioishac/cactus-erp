package br.com.cactusdigital.erp.fiscal.mapper;

import br.com.cactusdigital.erp.fiscal.dto.CteCabecalhoResponse;
import br.com.cactusdigital.erp.fiscal.dto.CteComponenteResponse;
import br.com.cactusdigital.erp.fiscal.dto.CartaCorrecaoResponse;
import br.com.cactusdigital.erp.fiscal.dto.InutilizacaoNumeracaoNfeResponse;
import br.com.cactusdigital.erp.fiscal.dto.ListaServicoMunicipalRequest;
import br.com.cactusdigital.erp.fiscal.dto.ListaServicoMunicipalResponse;
import br.com.cactusdigital.erp.fiscal.dto.NotaFiscalConsumidorItemResponse;
import br.com.cactusdigital.erp.fiscal.dto.NotaFiscalConsumidorResponse;
import br.com.cactusdigital.erp.fiscal.dto.NotaFiscalEletronicaItemResponse;
import br.com.cactusdigital.erp.fiscal.dto.NotaFiscalEletronicaResponse;
import br.com.cactusdigital.erp.fiscal.dto.NotaFiscalServicoItemResponse;
import br.com.cactusdigital.erp.fiscal.dto.NotaFiscalServicoResponse;
import br.com.cactusdigital.erp.fiscal.dto.SagaExecucaoPassoResponse;
import br.com.cactusdigital.erp.fiscal.dto.SagaExecucaoResponse;
import br.com.cactusdigital.erp.fiscal.entity.CteCabecalho;
import br.com.cactusdigital.erp.fiscal.entity.CteComponente;
import br.com.cactusdigital.erp.fiscal.entity.CartaCorrecaoNfe;
import br.com.cactusdigital.erp.fiscal.entity.InutilizacaoNumeracaoNfe;
import br.com.cactusdigital.erp.fiscal.entity.ListaServicoMunicipal;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalConsumidor;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalConsumidorItem;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronica;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronicaItem;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalServico;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalServicoItem;
import br.com.cactusdigital.erp.fiscal.entity.SagaExecucao;
import br.com.cactusdigital.erp.fiscal.entity.SagaExecucaoPasso;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = "spring")
public interface FiscalMapper {

    @Mapping(target = "orientacao", expression = "java(br.com.cactusdigital.erp.fiscal.service.CatalogoRejeicoesSefaz.orientar(notaFiscal.getCodigoStatusSefaz()))")
    NotaFiscalEletronicaResponse toResponse(NotaFiscalEletronica notaFiscal);

    @Mapping(target = "orientacao", expression = "java(br.com.cactusdigital.erp.fiscal.service.CatalogoRejeicoesSefaz.orientar(inutilizacao.getCodigoStatusSefaz()))")
    InutilizacaoNumeracaoNfeResponse toResponse(InutilizacaoNumeracaoNfe inutilizacao);

    @Mapping(target = "orientacao", expression = "java(br.com.cactusdigital.erp.fiscal.service.CatalogoRejeicoesSefaz.orientar(carta.getCodigoStatusSefaz()))")
    CartaCorrecaoResponse toResponse(CartaCorrecaoNfe carta);

    NotaFiscalEletronicaItemResponse toResponse(NotaFiscalEletronicaItem item);

    ListaServicoMunicipalResponse toResponse(ListaServicoMunicipal listaServico);

    /** Lookup simples (sem FK pra resolver) mapeia request -> entidade direto — mesmo padrão de {@code ProdutoMapper.toEntity(ProdutoUnidadeRequest)}. */
    @Mapping(target = "id", ignore = true)
    ListaServicoMunicipal toEntity(ListaServicoMunicipalRequest request);

    @Mapping(target = "id", ignore = true)
    void atualizar(ListaServicoMunicipalRequest request, @MappingTarget ListaServicoMunicipal entity);

    NotaFiscalServicoResponse toResponse(NotaFiscalServico notaFiscalServico);

    @Mapping(target = "listaServicoId", source = "listaServico.id")
    @Mapping(target = "listaServicoDescricao", source = "listaServico.descricao")
    NotaFiscalServicoItemResponse toResponse(NotaFiscalServicoItem item);

    CteCabecalhoResponse toResponse(CteCabecalho cte);

    CteComponenteResponse toResponse(CteComponente componente);

    br.com.cactusdigital.erp.fiscal.dto.CteDuplicataResponse toResponse(br.com.cactusdigital.erp.fiscal.entity.CteDuplicata duplicata);

    br.com.cactusdigital.erp.fiscal.dto.CteDocumentoTransportadoResponse toResponse(br.com.cactusdigital.erp.fiscal.entity.CteDocumentoTransportado documento);

    NotaFiscalConsumidorResponse toResponse(NotaFiscalConsumidor nota);

    NotaFiscalConsumidorItemResponse toResponse(NotaFiscalConsumidorItem item);

    br.com.cactusdigital.erp.fiscal.dto.MdfeCabecalhoResponse toResponse(br.com.cactusdigital.erp.fiscal.entity.MdfeCabecalho mdfe);

    @Mapping(target = "cteCabecalhoId", source = "cteCabecalho.id")
    @Mapping(target = "cteSerie", source = "cteCabecalho.serie")
    @Mapping(target = "cteNumero", source = "cteCabecalho.numero")
    @Mapping(target = "cteChaveAcesso", source = "cteCabecalho.chaveAcesso")
    @Mapping(target = "notaFiscalId", source = "notaFiscal.id")
    @Mapping(target = "nfeSerie", source = "notaFiscal.serie")
    @Mapping(target = "nfeNumero", source = "notaFiscal.numero")
    @Mapping(target = "nfeChaveAcesso", source = "notaFiscal.chaveAcesso")
    br.com.cactusdigital.erp.fiscal.dto.MdfeDocumentoVinculadoResponse toResponse(br.com.cactusdigital.erp.fiscal.entity.MdfeDocumentoVinculado documento);

    SagaExecucaoResponse toResponse(SagaExecucao sagaExecucao);

    SagaExecucaoPassoResponse toResponse(SagaExecucaoPasso passo);
}
