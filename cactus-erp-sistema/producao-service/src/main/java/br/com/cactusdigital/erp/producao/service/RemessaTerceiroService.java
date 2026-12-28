package br.com.cactusdigital.erp.producao.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.producao.client.ProdutoCatalogo;
import br.com.cactusdigital.erp.producao.client.ProdutoInfo;
import br.com.cactusdigital.erp.producao.dto.RemessaTerceiroDto;
import br.com.cactusdigital.erp.producao.entity.RemessaTerceiro;
import br.com.cactusdigital.erp.producao.entity.RetornoTerceiro;
import br.com.cactusdigital.erp.producao.exception.ProducaoErrorCode;
import br.com.cactusdigital.erp.producao.repository.RemessaTerceiroRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RemessaTerceiroService {

    private final RemessaTerceiroRepository repository;
    private final ProdutoCatalogo catalogo;

    @Transactional(readOnly = true)
    public Page<RemessaTerceiroDto> listar(Long empresaId, Boolean pendente, Pageable pageable) {
        Page<RemessaTerceiro> pagina = pendente == null ? repository.findByEmpresaId(empresaId, pageable)
                : repository.findByEmpresaIdAndPendente(empresaId, pendente, pageable);
        return pagina.map(RemessaTerceiroService::converter);
    }

    @Transactional
    public RemessaTerceiroDto criar(RemessaTerceiroDto dto) {
        if (dto.prazoRetorno() != null && dto.prazoRetorno().isBefore(dto.dataRemessa())) {
            throw new BusinessException(ProducaoErrorCode.REMESSA_DATA_INVALIDA);
        }
        ProdutoInfo produto = catalogo.buscar(dto.produtoId());
        RemessaTerceiro remessa = new RemessaTerceiro();
        remessa.setEmpresaId(dto.empresaId());
        remessa.setTerceiro(dto.terceiro().trim());
        remessa.setProdutoId(produto.id());
        remessa.setProdutoNome(produto.nome());
        remessa.setUnidade(produto.produtoUnidadeSigla());
        remessa.setQuantidade(dto.quantidade());
        remessa.setDataRemessa(dto.dataRemessa());
        remessa.setPrazoRetorno(dto.prazoRetorno());
        remessa.setDocumento(dto.documento());
        return converter(repository.save(remessa));
    }

    @Transactional
    public RemessaTerceiroDto retornar(Long id, Long empresaId, RemessaTerceiroDto.Retorno retorno) {
        RemessaTerceiro remessa = entidade(id, empresaId);
        if (retorno.data().isBefore(remessa.getDataRemessa())) {
            throw new BusinessException(ProducaoErrorCode.REMESSA_DATA_INVALIDA);
        }
        if (retorno.quantidade().compareTo(remessa.saldo()) > 0) {
            throw new BusinessException(ProducaoErrorCode.REMESSA_RETORNO_EXCEDE_SALDO);
        }
        remessa.retornar(new RetornoTerceiro(retorno.data(), retorno.quantidade(), retorno.documento()));
        return converter(repository.saveAndFlush(remessa));
    }

    /** Só desfaz lançamento errado: com retorno registrado, fica no histórico. */
    @Transactional
    public void excluir(Long id, Long empresaId) {
        RemessaTerceiro remessa = entidade(id, empresaId);
        if (!remessa.getRetornos().isEmpty()) {
            throw new BusinessException(ProducaoErrorCode.REMESSA_COM_RETORNO);
        }
        repository.delete(remessa);
    }

    private RemessaTerceiro entidade(Long id, Long empresaId) {
        return repository.findById(id).filter(r -> r.getEmpresaId().equals(empresaId))
                .orElseThrow(() -> NotFoundException.of("Remessa", id));
    }

    private static RemessaTerceiroDto converter(RemessaTerceiro r) {
        return new RemessaTerceiroDto(r.getId(), r.getEmpresaId(), r.getTerceiro(), r.getProdutoId(), r.getProdutoNome(),
                r.getUnidade(), r.getQuantidade(), r.saldo(), r.getDataRemessa(), r.getPrazoRetorno(), r.getDocumento(),
                r.getRetornos().stream()
                        .map(x -> new RemessaTerceiroDto.Retorno(x.getData(), x.getQuantidade(), x.getDocumento()))
                        .toList());
    }
}
