package br.com.cactusdigital.erp.compras.service;

import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport;
import br.com.cactusdigital.erp.compras.client.CadastroClient;
import br.com.cactusdigital.erp.compras.dto.RequisicaoCompraRequest;
import br.com.cactusdigital.erp.compras.dto.RequisicaoCompraResponse;
import br.com.cactusdigital.erp.compras.entity.RequisicaoCompra;
import br.com.cactusdigital.erp.compras.entity.RequisicaoCompraItem;
import br.com.cactusdigital.erp.compras.entity.SituacaoRequisicaoCompra;
import br.com.cactusdigital.erp.compras.exception.ComprasErrorCode;
import br.com.cactusdigital.erp.compras.mapper.ComprasMapper;
import br.com.cactusdigital.erp.compras.repository.RequisicaoCompraRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RequisicaoCompraService {

    private final RequisicaoCompraRepository repository;
    private final ComprasMapper mapper;
    private final CadastroClient cadastroClient;

    @Transactional(readOnly = true)
    public Page<RequisicaoCompraResponse> listar(Long empresaId, Long colaboradorId, Pageable pageable) {
        Page<RequisicaoCompra> pagina = repository.filtrar(empresaPermitida(empresaId), colaboradorId, pageable);
        return PaginatedFetchSupport.comColecoesCarregadas(
                pagina, RequisicaoCompra::getId, repository::buscarComItens, mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public RequisicaoCompraResponse buscarPorId(Long id) {
        return mapper.toResponse(buscarEntidade(id));
    }

    /** Sem transação própria: a consulta ao cadastro não retém conexão e o save grava requisição e itens juntos. */
    public RequisicaoCompraResponse criar(RequisicaoCompraRequest request) {
        cadastroClient.exigirProdutosAtivos(request.itens().stream().map(item -> item.produtoId()).toList());
        cadastroClient.exigirColaborador(request.colaboradorId());
        RequisicaoCompra requisicao = RequisicaoCompra.builder()
                .empresaId(empresaPermitida(request.empresaId()))
                .colaboradorId(request.colaboradorId())
                .tipo(request.tipo())
                .descricao(request.descricao())
                .dataRequisicao(request.dataRequisicao())
                .situacao(SituacaoRequisicaoCompra.ABERTA)
                .observacao(request.observacao())
                .build();

        request.itens().forEach(itemRequest -> requisicao.getItens().add(RequisicaoCompraItem.builder()
                .requisicao(requisicao)
                .produtoId(itemRequest.produtoId())
                .quantidade(itemRequest.quantidade())
                .build()));

        return mapper.toResponse(repository.save(requisicao));
    }

    @Transactional
    public RequisicaoCompraResponse cancelar(Long id) {
        RequisicaoCompra requisicao = bloquear(id);
        if (requisicao.getSituacao() == SituacaoRequisicaoCompra.PEDIDO_GERADO) {
            throw new ConflictException(ComprasErrorCode.REQUISICAO_SITUACAO_INVALIDA);
        }
        requisicao.setSituacao(SituacaoRequisicaoCompra.CANCELADA);
        return mapper.toResponse(requisicao);
    }

    /** Chamado pelo {@code PedidoCompraService} quando um pedido nasce direto desta
     * requisição ou de uma cotação vinculada a ela. */
    @Transactional
    public void marcarPedidoGerado(Long id, Long empresaPedido) {
        RequisicaoCompra requisicao = bloquear(id);
        if (requisicao.getEmpresaId() != null && !requisicao.getEmpresaId().equals(empresaPedido)) {
            throw new ConflictException(ComprasErrorCode.REQUISICAO_SITUACAO_INVALIDA);
        }
        if (requisicao.getSituacao() == SituacaoRequisicaoCompra.CANCELADA) {
            throw new ConflictException(ComprasErrorCode.REQUISICAO_SITUACAO_INVALIDA);
        }
        requisicao.setSituacao(SituacaoRequisicaoCompra.PEDIDO_GERADO);
    }

    private RequisicaoCompra bloquear(Long id) {
        return repository.buscarParaAtualizar(id).filter(RequisicaoCompraService::visivel)
                .orElseThrow(() -> NotFoundException.of("Requisição de compra", id));
    }

    RequisicaoCompra buscarEntidade(Long id) {
        return repository.findById(id).filter(RequisicaoCompraService::visivel)
                .orElseThrow(() -> NotFoundException.of("Requisição de compra", id));
    }

    private static boolean visivel(RequisicaoCompra requisicao) {
        Long ativa = empresaDoToken();
        return ativa == null || requisicao.getEmpresaId() == null || ativa.equals(requisicao.getEmpresaId());
    }

    /** Empresa pedida, ou a ativa do token. Usuário não alcança empresa diferente da ativa. */
    private static Long empresaPermitida(Long pedida) {
        Long ativa = empresaDoToken();
        if (ativa == null) {
            return pedida;
        }
        if (pedida != null && !pedida.equals(ativa)) {
            throw new AccessDeniedException("Empresa diferente da empresa ativa");
        }
        return ativa;
    }

    /** Nulo em conta de serviço (sem empresa ativa no token). */
    private static Long empresaDoToken() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof Jwt jwt && jwt.getClaim("empresaId") instanceof Number n
                ? n.longValue() : null;
    }
}
