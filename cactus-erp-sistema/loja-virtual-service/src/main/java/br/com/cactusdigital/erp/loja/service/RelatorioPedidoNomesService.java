package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.report.NomeLookup;
import br.com.cactusdigital.erp.common.report.NomeResolver;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Nome da loja no cabeçalho do relatório exportado (PDF/Excel). A loja é dado local do
 * loja-virtual-service — sem chamada HTTP; se não encontrar, "#id" (ver {@link NomeResolver}).
 */
@Service
public class RelatorioPedidoNomesService {

    private final NomeLookup lojas;

    public RelatorioPedidoNomesService(LojaRepository lojaRepository) {
        this.lojas = ids -> {
            Map<Long, String> nomes = new HashMap<>();
            lojaRepository.findAllById(ids).forEach(l -> nomes.put(l.getId(), l.getNome()));
            return nomes;
        };
    }

    /** Nome da loja ("#id" se não resolver; "Todas" se sem filtro). */
    public String nomeLoja(Long lojaId) {
        return lojaId != null ? NomeResolver.nomeUnico(lojas, lojaId) : "Todas";
    }
}
