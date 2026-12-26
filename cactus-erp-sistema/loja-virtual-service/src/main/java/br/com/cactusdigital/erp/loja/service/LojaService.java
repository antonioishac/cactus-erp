package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.dto.LojaRequest;
import br.com.cactusdigital.erp.loja.dto.LojaResponse;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.SituacaoAssinatura;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.mapper.LojaVirtualMapper;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Loja — o tenant da plataforma. Ver Javadoc de {@link Loja} pro desenho completo. */
@Service
@RequiredArgsConstructor
public class LojaService {

    private final LojaRepository repository;
    private final br.com.cactusdigital.erp.loja.config.EscopoLoja escopo;
    private final LimitePlanoProdutos limitePlano;
    private final br.com.cactusdigital.erp.loja.repository.ProdutoLojaRepository produtoRepository;
    private final br.com.cactusdigital.erp.loja.repository.MensalidadeLojaRepository mensalidadeRepository;
    private final LojaVirtualMapper mapper;

    @Transactional(readOnly = true)
    public Page<LojaResponse> listar(Pageable pageable) {
        Long minha = escopo.lojaDoToken();
        if (minha != null) {
            return new org.springframework.data.domain.PageImpl<>(
                    repository.findById(minha).map(mapper::toResponse).stream().toList(), pageable, 1);
        }
        Long empresaId = escopo.empresaRestrita();
        var pagina = empresaId == null ? repository.findAll(pageable)
                : repository.findByEmpresaIdIsNullOrEmpresaId(empresaId, pageable);
        return pagina.map(mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public LojaResponse buscarPorId(Long id) {
        return mapper.toResponse(buscarEntidade(id));
    }

    @Transactional
    public LojaResponse criar(LojaRequest request) {
        escopo.exigirStaff();
        if (repository.existsBySubdominio(request.subdominio())) {
            throw new ConflictException(LojaVirtualErrorCode.SUBDOMINIO_JA_UTILIZADO);
        }
        Loja loja = mapper.toEntity(request);
        loja.setDataInicioAssinatura(LocalDate.now());
        return mapper.toResponse(repository.save(loja));
    }

    @Transactional
    public LojaResponse atualizar(Long id, LojaRequest request) {
        escopo.exigir(id);
        if (repository.existsBySubdominioAndIdNot(request.subdominio(), id)) {
            throw new ConflictException(LojaVirtualErrorCode.SUBDOMINIO_JA_UTILIZADO);
        }
        Loja loja = buscarEntidade(id);
        Long empresaId = loja.getEmpresaId();
        String subdominio = loja.getSubdominio();
        var plano = loja.getPlanoAssinatura();
        mapper.atualizar(request, loja);
        if (escopo.lojaDoToken() != null) {
            // emissor fiscal, endereço da loja e plano são da plataforma: o lojista não os troca
            loja.setEmpresaId(empresaId);
            loja.setSubdominio(subdominio);
            loja.setPlanoAssinatura(plano);
        }
        return mapper.toResponse(loja);
    }

    @Transactional
    public LojaResponse cancelarAssinatura(Long id) {
        escopo.exigirStaff();
        Loja loja = buscarEntidade(id);
        loja.setSituacaoAssinatura(SituacaoAssinatura.CANCELADA);
        return mapper.toResponse(loja);
    }

    @Transactional
    public LojaResponse reativarAssinatura(Long id) {
        escopo.exigirStaff();
        Loja loja = buscarEntidade(id);
        loja.setSituacaoAssinatura(SituacaoAssinatura.ATIVA);
        return mapper.toResponse(loja);
    }

    @Transactional(readOnly = true)
    public br.com.cactusdigital.erp.loja.dto.UsoPlanoResponse usoDoPlano(Long id) {
        Loja loja = buscarEntidade(id);
        return new br.com.cactusdigital.erp.loja.dto.UsoPlanoResponse(
                loja.getPlanoAssinatura(), limitePlano.limite(loja), produtoRepository.countByLojaId(id),
                mensalidadeRepository.countByLojaIdAndSituacaoCobrancaAndVencimentoBefore(
                        id, br.com.cactusdigital.erp.loja.entity.SituacaoMensalidade.ABERTA, java.time.LocalDate.now()));
    }

    Loja buscarEntidade(Long id) {
        escopo.exigir(id);
        return repository.findById(id).orElseThrow(() -> NotFoundException.of("Loja", id));
    }
}
