package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.LojaAdminDto.UsuarioRequest;
import br.com.cactusdigital.erp.loja.dto.LojaAdminDto.UsuarioResponse;
import br.com.cactusdigital.erp.loja.entity.UsuarioLoja;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.UsuarioLojaRepository;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Equipe da loja e seus papéis. O convite/login do usuário é feito pelo seguranca-service; aqui fica o cadastro e o papel. */
@Service
@RequiredArgsConstructor
public class UsuarioLojaService {

    private final UsuarioLojaRepository repository;
    private final LojaService lojaService;
    private final EscopoLoja escopo;

    @Transactional(readOnly = true)
    public List<UsuarioResponse> listar(Long lojaId) {
        escopo.exigir(lojaId);
        return repository.findByLojaIdOrderByNomeAsc(lojaId).stream().map(UsuarioLojaService::dto).toList();
    }

    @Transactional
    public UsuarioResponse criar(UsuarioRequest r) {
        escopo.exigir(r.lojaId());
        lojaService.buscarEntidade(r.lojaId());
        String email = r.email().trim().toLowerCase(Locale.ROOT);
        if (repository.existsByLojaIdAndEmail(r.lojaId(), email)) {
            throw new ConflictException(LojaVirtualErrorCode.USUARIO_LOJA_EMAIL_JA_UTILIZADO);
        }
        return dto(repository.save(UsuarioLoja.builder().lojaId(r.lojaId()).nome(r.nome().trim()).email(email).papel(r.papel())
                .situacao(r.situacao() == null ? Situacao.ATIVO : r.situacao()).build()));
    }

    @Transactional
    public UsuarioResponse atualizar(Long id, UsuarioRequest r) {
        UsuarioLoja u = buscar(id);
        u.setNome(r.nome().trim());
        u.setPapel(r.papel());
        if (r.situacao() != null) {
            u.setSituacao(r.situacao());
        }
        return dto(u);
    }

    @Transactional
    public void excluir(Long id) {
        repository.delete(buscar(id));
    }

    private UsuarioLoja buscar(Long id) {
        UsuarioLoja u = repository.findById(id).orElseThrow(() -> NotFoundException.of("Usuário da loja", id));
        escopo.exigir(u.getLojaId());
        return u;
    }

    private static UsuarioResponse dto(UsuarioLoja u) {
        return new UsuarioResponse(u.getId(), u.getLojaId(), u.getNome(), u.getEmail(), u.getPapel(), u.getSituacao());
    }
}
