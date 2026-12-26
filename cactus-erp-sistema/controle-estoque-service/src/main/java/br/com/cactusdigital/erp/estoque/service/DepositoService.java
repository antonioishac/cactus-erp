package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.estoque.dto.DepositoRequest;
import br.com.cactusdigital.erp.estoque.dto.DepositoResponse;
import br.com.cactusdigital.erp.estoque.entity.Deposito;
import br.com.cactusdigital.erp.estoque.exception.EstoqueErrorCode;
import br.com.cactusdigital.erp.estoque.mapper.EstoqueMapper;
import br.com.cactusdigital.erp.estoque.repository.DepositoRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DepositoService {

    private final DepositoRepository repository;
    private final EstoqueMapper mapper;

    @Transactional(readOnly = true)
    public Page<DepositoResponse> listar(Long empresaId, Pageable pageable) {
        if (empresaId != null) {
            EscopoEmpresa.exigir(empresaId);
        }
        Long filtro = empresaId != null ? empresaId : EscopoEmpresa.restrita();
        Page<Deposito> pagina = filtro != null
                ? repository.findByEmpresaId(filtro, pageable)
                : repository.findAll(pageable);
        return pagina.map(mapper::toResponse);
    }

    /** Lookup em lote id -> nome (código + nome) pros relatórios exportados; ids inexistentes ficam fora do mapa. */
    @Transactional(readOnly = true)
    public Map<Long, String> nomes(List<Long> ids) {
        Map<Long, String> resultado = new LinkedHashMap<>();
        if (!ids.isEmpty()) {
            repository.findAllById(ids).forEach(d -> {
                if (EscopoEmpresa.restrita() == null || EscopoEmpresa.permite(d.getEmpresaId())) {
                    resultado.put(d.getId(), d.getNome());
                }
            });
        }
        return resultado;
    }

    @Transactional(readOnly = true)
    public List<DepositoResponse> listarAtivosDaEmpresa(Long empresaId) {
        EscopoEmpresa.exigir(empresaId);
        return repository.findByEmpresaIdOrderByCodigoAsc(empresaId).stream()
                .map(mapper::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public DepositoResponse buscarPorId(Long id) {
        Deposito deposito = buscarEntidade(id);
        EscopoEmpresa.exigir(deposito);
        return mapper.toResponse(deposito);
    }

    @Transactional
    public DepositoResponse criar(DepositoRequest request) {
        EscopoEmpresa.exigir(request.empresaId());
        if (repository.findByEmpresaIdAndCodigo(request.empresaId(), request.codigo()).isPresent()) {
            throw new ConflictException(EstoqueErrorCode.DEPOSITO_CODIGO_DUPLICADO);
        }
        Deposito deposito = Deposito.builder()
                .empresaId(request.empresaId())
                .codigo(request.codigo())
                .nome(request.nome())
                .tipo(request.tipo())
                .situacao(request.situacao())
                .build();
        return mapper.toResponse(repository.save(deposito));
    }

    @Transactional
    public DepositoResponse atualizar(Long id, DepositoRequest request) {
        Deposito deposito = buscarEntidade(id);
        EscopoEmpresa.exigir(deposito);
        EscopoEmpresa.exigir(request.empresaId());
        repository.findByEmpresaIdAndCodigo(request.empresaId(), request.codigo())
                .filter(existente -> !existente.getId().equals(id))
                .ifPresent(existente -> {
                    throw new ConflictException(EstoqueErrorCode.DEPOSITO_CODIGO_DUPLICADO);
                });
        deposito.setEmpresaId(request.empresaId());
        deposito.setCodigo(request.codigo());
        deposito.setNome(request.nome());
        deposito.setTipo(request.tipo());
        deposito.setSituacao(request.situacao());
        return mapper.toResponse(deposito);
    }

    @Transactional
    public void excluir(Long id) {
        Deposito deposito = buscarEntidade(id);
        EscopoEmpresa.exigir(deposito);
        repository.delete(deposito);
    }

    /** Depósitos ativos das filiais informadas (as do usuário), para escolher a outra ponta da transferência. */
    @Transactional(readOnly = true)
    public java.util.List<DepositoResponse> listarAtivosDasEmpresas(java.util.Set<Long> empresaIds) {
        return empresaIds.stream().sorted()
                .flatMap(id -> repository.findByEmpresaIdOrderByCodigoAsc(id).stream())
                .filter(d -> d.getSituacao() == br.com.cactusdigital.erp.common.domain.Situacao.ATIVO)
                .map(mapper::toResponse).toList();
    }

    Deposito buscarEntidade(Long id) {
        return repository.findById(id).orElseThrow(() -> NotFoundException.of("Depósito", id));
    }
}
