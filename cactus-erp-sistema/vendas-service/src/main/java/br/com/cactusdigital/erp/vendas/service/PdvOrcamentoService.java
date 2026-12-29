package br.com.cactusdigital.erp.vendas.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.vendas.dto.PdvOrcamentoResponse;
import br.com.cactusdigital.erp.vendas.dto.PdvVendedorResponse;
import br.com.cactusdigital.erp.vendas.entity.SituacaoOrcamento;
import br.com.cactusdigital.erp.vendas.entity.VendaOrcamento;
import br.com.cactusdigital.erp.vendas.entity.Vendedor;
import br.com.cactusdigital.erp.vendas.exception.VendasErrorCode;
import br.com.cactusdigital.erp.vendas.repository.VendaOrcamentoRepository;
import br.com.cactusdigital.erp.vendas.repository.VendedorRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orçamento aprovado vendido no caixa. A reserva (orçamento {@code CONVERTIDO} com a referência do cupom) é o que
 * impede vender duas vezes: outro caixa e a conversão no ERP exigem {@code APROVADO}. Repetir a mesma referência é
 * aceito (reenvio após queda de rede).
 */
@Service
@RequiredArgsConstructor
public class PdvOrcamentoService {

    private final VendaOrcamentoRepository repository;
    private final VendedorRepository vendedorRepository;
    private final RelatorioVendasNomesService nomes;

    @Transactional(readOnly = true)
    public List<PdvOrcamentoResponse> aprovados(Long empresaId) {
        List<VendaOrcamento> lista = repository
                .findTop100ByEmpresaIdAndSituacaoOrderByIdDesc(empresaId, SituacaoOrcamento.APROVADO).stream()
                .filter(o -> !vencido(o) && !o.getItens().isEmpty())
                .toList();
        Map<Long, String> porVendedor = nomes.nomesDeVendedores(lista.stream().map(o -> o.getVendedor().getId()).toList());
        return lista.stream().map(o -> resposta(o, porVendedor)).toList();
    }

    @Transactional
    public PdvOrcamentoResponse reservar(Long empresaId, Long id, String referencia) {
        VendaOrcamento orcamento = buscar(empresaId, id);
        if (!referencia.equals(orcamento.getPdvReferencia())) {
            if (orcamento.getSituacao() != SituacaoOrcamento.APROVADO) {
                throw new BusinessException(VendasErrorCode.ORCAMENTO_SITUACAO_INVALIDA);
            }
            if (vencido(orcamento)) {
                throw new BusinessException(VendasErrorCode.ORCAMENTO_VENCIDO);
            }
            orcamento.setSituacao(SituacaoOrcamento.CONVERTIDO);
            orcamento.setPdvReferencia(referencia);
        }
        return resposta(orcamento, nomes.nomesDeVendedores(List.of(orcamento.getVendedor().getId())));
    }

    /** Cupom cancelado no caixa: o orçamento volta a APROVADO. Sem efeito se a reserva não é desse cupom. */
    @Transactional
    public void liberar(Long empresaId, Long id, String referencia) {
        VendaOrcamento orcamento = buscar(empresaId, id);
        if (referencia.equals(orcamento.getPdvReferencia())) {
            orcamento.setSituacao(SituacaoOrcamento.APROVADO);
            orcamento.setPdvReferencia(null);
        }
    }

    @Transactional(readOnly = true)
    public List<PdvVendedorResponse> vendedores() {
        List<Long> ids = vendedorRepository.findAll().stream()
                .filter(v -> v.getSituacao() == br.com.cactusdigital.erp.common.domain.Situacao.ATIVO)
                .map(Vendedor::getId).sorted().toList();
        Map<Long, String> porVendedor = nomes.nomesDeVendedores(ids);
        return ids.stream().map(i -> new PdvVendedorResponse(i, porVendedor.getOrDefault(i, "Vendedor #" + i))).toList();
    }

    private VendaOrcamento buscar(Long empresaId, Long id) {
        return repository.buscarParaAtualizar(id)
                .filter(o -> empresaId.equals(o.getEmpresaId()))
                .orElseThrow(() -> new BusinessException(VendasErrorCode.ORCAMENTO_NAO_ENCONTRADO));
    }

    private static boolean vencido(VendaOrcamento o) {
        return o.getValidade() != null && o.getValidade().isBefore(LocalDate.now());
    }

    private static PdvOrcamentoResponse resposta(VendaOrcamento o, Map<Long, String> porVendedor) {
        Long vendedorId = o.getVendedor().getId();
        return new PdvOrcamentoResponse(o.getId(), o.getCodigo(), o.getValidade(), o.getClienteId(), vendedorId,
                porVendedor.getOrDefault(vendedorId, "Vendedor #" + vendedorId), o.getValorFrete(), o.getValorTotal(),
                o.getItens().stream().map(i -> new PdvOrcamentoResponse.Item(
                        i.getProdutoId(), i.getQuantidade(), i.getValorUnitario(), i.getValorDesconto())).toList());
    }
}
