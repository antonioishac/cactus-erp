package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.LojaAdminDto.MenuRequest;
import br.com.cactusdigital.erp.loja.dto.LojaAdminDto.MenuResponse;
import br.com.cactusdigital.erp.loja.entity.MenuItemLoja;
import br.com.cactusdigital.erp.loja.entity.PosicaoMenu;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.MenuItemLojaRepository;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Menus do cabeçalho e do rodapé, com ordem manual. */
@Service
@RequiredArgsConstructor
public class MenuLojaService {

    private final MenuItemLojaRepository repository;
    private final LojaService lojaService;
    private final EscopoLoja escopo;

    @Transactional(readOnly = true)
    public List<MenuResponse> listar(Long lojaId) {
        escopo.exigir(lojaId);
        return repository.findByLojaIdOrderByPosicaoAscOrdemAscIdAsc(lojaId).stream().map(MenuLojaService::dto).toList();
    }

    @Transactional(readOnly = true)
    public List<MenuResponse> ativos(Long lojaId) {
        return repository.findByLojaIdOrderByPosicaoAscOrdemAscIdAsc(lojaId).stream()
                .filter(m -> m.getSituacao() == Situacao.ATIVO).map(MenuLojaService::dto).toList();
    }

    @Transactional
    public MenuResponse criar(MenuRequest r) {
        escopo.exigir(r.lojaId());
        lojaService.buscarEntidade(r.lojaId());
        int proxima = repository.findByLojaIdOrderByPosicaoAscOrdemAscIdAsc(r.lojaId()).stream()
                .filter(m -> m.getPosicao() == r.posicao()).mapToInt(MenuItemLoja::getOrdem).max().orElse(-1) + 1;
        return dto(repository.save(MenuItemLoja.builder().lojaId(r.lojaId()).posicao(r.posicao()).rotulo(r.rotulo().trim())
                .url(r.url().trim()).ordem(proxima).situacao(r.situacao() == null ? Situacao.ATIVO : r.situacao()).build()));
    }

    @Transactional
    public MenuResponse atualizar(Long id, MenuRequest r) {
        MenuItemLoja m = buscar(id);
        m.setRotulo(r.rotulo().trim());
        m.setUrl(r.url().trim());
        if (r.situacao() != null) {
            m.setSituacao(r.situacao());
        }
        return dto(m);
    }

    @Transactional
    public void excluir(Long id) {
        repository.delete(buscar(id));
    }

    /** Ids na nova ordem; devem ser exatamente os itens da posição. */
    @Transactional
    public List<MenuResponse> reordenar(Long lojaId, PosicaoMenu posicao, List<Long> ids) {
        escopo.exigir(lojaId);
        Map<Long, MenuItemLoja> doGrupo = repository.findByLojaIdOrderByPosicaoAscOrdemAscIdAsc(lojaId).stream()
                .filter(m -> m.getPosicao() == posicao).collect(Collectors.toMap(MenuItemLoja::getId, Function.identity()));
        if (ids.size() != doGrupo.size() || !doGrupo.keySet().containsAll(ids)) {
            throw new BusinessException(LojaVirtualErrorCode.CONFIGURACAO_LOJA_INVALIDA, "Envie todos os itens do menu, sem repetir");
        }
        for (int i = 0; i < ids.size(); i++) {
            doGrupo.get(ids.get(i)).setOrdem(i);
        }
        return listar(lojaId);
    }

    private MenuItemLoja buscar(Long id) {
        MenuItemLoja m = repository.findById(id).orElseThrow(() -> NotFoundException.of("Item de menu", id));
        escopo.exigir(m.getLojaId());
        return m;
    }

    private static MenuResponse dto(MenuItemLoja m) {
        return new MenuResponse(m.getId(), m.getLojaId(), m.getPosicao(), m.getRotulo(), m.getUrl(), m.getOrdem(), m.getSituacao());
    }
}
