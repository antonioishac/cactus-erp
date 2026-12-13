package br.com.cactusdigital.erp.ged.service;

import br.com.cactusdigital.erp.common.report.NomeLookup;
import br.com.cactusdigital.erp.common.report.NomeResolver;
import br.com.cactusdigital.erp.ged.repository.PastaDocumentoRepository;
import br.com.cactusdigital.erp.ged.repository.TipoDocumentoRepository;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Resolve o nome de pasta e tipo de documento para o cabeçalho dos relatórios exportados (PDF/Excel).
 * Ambos são dado local do GED — sem HTTP; se não achar ou o banco falhar, "#id" (ver {@link NomeResolver}).
 */
@Service
public class RelatorioDocumentoNomesService {

    private final NomeLookup pastas;
    private final NomeLookup tipos;

    public RelatorioDocumentoNomesService(PastaDocumentoRepository pastaRepository, TipoDocumentoRepository tipoRepository) {
        this.pastas = ids -> {
            Map<Long, String> nomes = new HashMap<>();
            pastaRepository.findAllById(ids).forEach(p -> nomes.put(p.getId(), p.getNome()));
            return nomes;
        };
        this.tipos = ids -> {
            Map<Long, String> nomes = new HashMap<>();
            tipoRepository.findAllById(ids).forEach(t -> nomes.put(t.getId(), t.getNome()));
            return nomes;
        };
    }

    /** Nome de uma pasta; "#id" se não resolver. */
    public String nomePasta(Long pastaId) {
        return NomeResolver.nomeOuId(NomeResolver.resolver(pastas, List.of(pastaId)), pastaId);
    }

    /** Nome de um tipo de documento; "#id" se não resolver. */
    public String nomeTipo(Long tipoDocumentoId) {
        return NomeResolver.nomeOuId(NomeResolver.resolver(tipos, List.of(tipoDocumentoId)), tipoDocumentoId);
    }
}
