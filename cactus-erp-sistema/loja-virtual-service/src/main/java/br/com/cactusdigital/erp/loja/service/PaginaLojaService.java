package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.LojaAdminDto.PaginaRequest;
import br.com.cactusdigital.erp.loja.dto.LojaAdminDto.PaginaResponse;
import br.com.cactusdigital.erp.loja.entity.PaginaLoja;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.PaginaLojaRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Páginas institucionais (texto puro). A vitrine só enxerga as ativas. */
@Service
@RequiredArgsConstructor
public class PaginaLojaService {

    private final PaginaLojaRepository repository;
    private final LojaService lojaService;
    private final VitrineService vitrineService;
    private final EscopoLoja escopo;

    @Transactional(readOnly = true)
    public List<PaginaResponse> listar(Long lojaId) {
        escopo.exigir(lojaId);
        return repository.findByLojaIdOrderByTituloAsc(lojaId).stream().map(PaginaLojaService::dto).toList();
    }

    @Transactional
    public PaginaResponse criar(PaginaRequest r) {
        escopo.exigir(r.lojaId());
        lojaService.buscarEntidade(r.lojaId());
        if (repository.existsByLojaIdAndSlug(r.lojaId(), r.slug())) {
            throw new ConflictException(LojaVirtualErrorCode.PAGINA_SLUG_JA_UTILIZADO);
        }
        return dto(repository.save(PaginaLoja.builder().lojaId(r.lojaId()).slug(r.slug()).titulo(r.titulo().trim())
                .conteudo(r.conteudo().trim()).situacao(r.situacao() == null ? Situacao.ATIVO : r.situacao()).build()));
    }

    @Transactional
    public PaginaResponse atualizar(Long id, PaginaRequest r) {
        PaginaLoja p = buscar(id);
        if (!p.getSlug().equals(r.slug()) && repository.existsByLojaIdAndSlug(p.getLojaId(), r.slug())) {
            throw new ConflictException(LojaVirtualErrorCode.PAGINA_SLUG_JA_UTILIZADO);
        }
        p.setSlug(r.slug());
        p.setTitulo(r.titulo().trim());
        p.setConteudo(r.conteudo().trim());
        if (r.situacao() != null) {
            p.setSituacao(r.situacao());
        }
        return dto(p);
    }

    @Transactional
    public void excluir(Long id) {
        repository.delete(buscar(id));
    }

    @Transactional(readOnly = true)
    public PaginaResponse daVitrine(String subdominio, String slug) {
        Long lojaId = vitrineService.lojaAtiva(subdominio).getId();
        return repository.findByLojaIdAndSlug(lojaId, slug).filter(p -> p.getSituacao() == Situacao.ATIVO).map(PaginaLojaService::dto)
                .orElseThrow(() -> NotFoundException.of("Página", slug));
    }

    private PaginaLoja buscar(Long id) {
        PaginaLoja p = repository.findById(id).orElseThrow(() -> NotFoundException.of("Página", id));
        escopo.exigir(p.getLojaId());
        return p;
    }

    private static PaginaResponse dto(PaginaLoja p) {
        return new PaginaResponse(p.getId(), p.getLojaId(), p.getSlug(), p.getTitulo(), p.getConteudo(), p.getSituacao(), p.getDataAtualizacao());
    }
}
