package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.loja.dto.BlocoConfiancaRequest;
import br.com.cactusdigital.erp.loja.entity.BlocoConfianca;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.BlocoConfiancaRepository;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Blocos de confiança da home: a lista enviada substitui a anterior, na ordem recebida (máx. 8). */
@Service
@RequiredArgsConstructor
public class BlocoConfiancaService {

    private final BlocoConfiancaRepository repository;
    private final LojaService lojaService;

    @Transactional(readOnly = true)
    public List<BlocoConfiancaRequest> listar(Long lojaId) {
        lojaService.buscarEntidade(lojaId);
        return repository.findByLojaIdOrderByOrdemAscIdAsc(lojaId).stream()
                .map(b -> new BlocoConfiancaRequest(b.getIcone(), b.getTitulo(), b.getDescricao())).toList();
    }

    @Transactional
    public void substituir(Long lojaId, List<BlocoConfiancaRequest> blocos) {
        lojaService.buscarEntidade(lojaId);
        if (blocos.size() > 8) {
            throw new BusinessException(LojaVirtualErrorCode.MENU_LIMITE);
        }
        repository.deleteByLojaId(lojaId);
        repository.flush();
        List<BlocoConfianca> novos = new ArrayList<>();
        for (int i = 0; i < blocos.size(); i++) {
            BlocoConfiancaRequest r = blocos.get(i);
            novos.add(BlocoConfianca.builder().lojaId(lojaId).icone(r.icone() == null ? "check" : r.icone())
                    .titulo(r.titulo().trim()).descricao(r.descricao() == null || r.descricao().isBlank() ? null : r.descricao().trim())
                    .ordem(i).build());
        }
        repository.saveAll(novos);
    }
}
