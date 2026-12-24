package br.com.cactusdigital.erp.producao.mapper;

import br.com.cactusdigital.erp.producao.dto.FichaItemResponse;
import br.com.cactusdigital.erp.producao.dto.FichaResponse;
import br.com.cactusdigital.erp.producao.entity.FichaTecnica;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class FichaMapper {

    public FichaResponse resumo(FichaTecnica f) {
        return converter(f, null);
    }

    public FichaResponse completa(FichaTecnica f) {
        return converter(f, f.getItens().stream()
                .map(i -> new FichaItemResponse(i.getId(), i.getProdutoId(), i.getQuantidade(), i.getUnidade(),
                        i.getFatorConversao(), i.getPerdaPercentual()))
                .toList());
    }

    private FichaResponse converter(FichaTecnica f, List<FichaItemResponse> itens) {
        return new FichaResponse(f.getId(), f.getEmpresaId(), f.getProdutoId(), f.getVersao(), f.getDescricao(), f.getTipo(),
                f.getRendimento(), f.getUnidade(), f.getVigenciaInicio(), f.getVigenciaFim(), f.getObservacao(),
                f.getSituacao(), itens, f.getDataAtualizacao());
    }
}
