package br.com.cactusdigital.erp.producao.mapper;

import br.com.cactusdigital.erp.producao.dto.FichaItemResponse;
import br.com.cactusdigital.erp.producao.dto.FichaResponse;
import br.com.cactusdigital.erp.producao.entity.FichaTecnica;
import br.com.cactusdigital.erp.producao.dto.OperacaoDto;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class FichaMapper {

    public FichaResponse resumo(FichaTecnica f) {
        return converter(f, null, null);
    }

    public FichaResponse completa(FichaTecnica f) {
        return converter(f, f.getItens().stream()
                .map(i -> new FichaItemResponse(i.getId(), i.getProdutoId(), i.getQuantidade(), i.getUnidade(),
                        i.getFatorConversao(), i.getPerdaPercentual()))
                .toList(), f.getOperacoes().stream()
                .map(o -> new OperacaoDto(o.getCentro().getId(), o.getDescricao(), o.getTempoPreparacaoMin(),
                        o.getTempoExecucaoMin()))
                .toList());
    }

    private FichaResponse converter(FichaTecnica f, List<FichaItemResponse> itens,
            List<OperacaoDto> operacoes) {
        return new FichaResponse(f.getId(), f.getEmpresaId(), f.getProdutoId(), f.getVersao(), f.getDescricao(), f.getTipo(),
                f.getRendimento(), f.getUnidade(), f.getVigenciaInicio(), f.getVigenciaFim(), f.getObservacao(),
                f.getSituacao(), itens, f.getDataAtualizacao(), operacoes);
    }
}
