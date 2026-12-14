package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.client.ErpClient;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.SituacaoErpResponse;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.SituacaoIntegracao;
import br.com.cactusdigital.erp.loja.entity.VarianteProdutoLoja;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.IntegracaoEstoqueRepository;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import br.com.cactusdigital.erp.loja.repository.VarianteProdutoLojaRepository;
import java.util.Objects;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

/**
 * Configuração do modo canal. Vincular depósito e produto é só da plataforma: são dados do ERP que movimentam
 * estoque de uma empresa. O lojista apenas acompanha e pede a sincronização.
 */
@Service
@RequiredArgsConstructor
public class ModoCanalService {

    private final LojaRepository lojaRepository;
    private final VarianteProdutoLojaRepository varianteRepository;
    private final IntegracaoEstoqueRepository integracaoRepository;
    private final br.com.cactusdigital.erp.loja.repository.IntegracaoFinanceiraRepository financeiraRepository;
    private final ErpSincronizacaoService sincronizacao;
    private final ErpClient erp;
    private final EscopoLoja escopo;

    public void vincularDeposito(Long lojaId, Long depositoId) {
        escopo.exigirStaff();
        Loja loja = buscarLoja(lojaId);
        if (depositoId != null) {
            boolean daEmpresa = chamarErp(() -> erp.deposito(depositoId))
                    .filter(d -> loja.getEmpresaId() != null && Objects.equals(d.empresaId(), loja.getEmpresaId()))
                    .isPresent();
            if (!daEmpresa) {
                throw new BusinessException(LojaVirtualErrorCode.DEPOSITO_ERP_INVALIDO);
            }
        }
        loja.setDepositoErpId(depositoId);
        lojaRepository.save(loja);
    }

    public void vincularCliente(Long lojaId, Long clienteId) {
        escopo.exigirStaff();
        Loja loja = buscarLoja(lojaId);
        if (clienteId != null) {
            if (loja.getEmpresaId() == null || chamarErp(() -> erp.cliente(clienteId)).isEmpty()) {
                throw new BusinessException(LojaVirtualErrorCode.CLIENTE_ERP_INVALIDO);
            }
        }
        loja.setClienteErpId(clienteId);
        lojaRepository.save(loja);
    }

    public void vincularProduto(Long varianteId, Long produtoId) {
        escopo.exigirStaff();
        VarianteProdutoLoja variante = varianteRepository.findById(varianteId)
                .orElseThrow(() -> NotFoundException.of("VarianteProdutoLoja", varianteId));
        if (produtoId != null) {
            if (chamarErp(() -> erp.produto(produtoId)).isEmpty()) {
                throw NotFoundException.of("Produto do ERP", produtoId);
            }
            Long lojaId = varianteRepository.lojaDaVariante(varianteId);
            // duas variantes no mesmo produto publicariam o mesmo saldo duas vezes
            if (varianteRepository.existsByProdutoLoja_LojaIdAndProdutoErpIdAndIdNot(lojaId, produtoId, varianteId)) {
                throw new BusinessException(LojaVirtualErrorCode.PRODUTO_ERP_JA_VINCULADO);
            }
        }
        variante.setProdutoErpId(produtoId);
        varianteRepository.save(variante);
    }

    public SituacaoErpResponse situacao(Long lojaId) {
        Loja loja = buscarLoja(lojaId);
        var estoque = integracaoRepository.findTop50ByLojaIdAndSituacaoNotOrderByIdAsc(lojaId, SituacaoIntegracao.ENVIADO).stream()
                .map(i -> new SituacaoErpResponse.Pendencia(i.getPedidoId(), i.getTipo().name(), i.getQuantidade(),
                        i.getSituacao(), i.getTentativas(), i.getUltimoErro()));
        var titulos = financeiraRepository.findTop50ByLojaIdAndSituacaoNotOrderByIdAsc(lojaId, SituacaoIntegracao.ENVIADO).stream()
                .map(i -> new SituacaoErpResponse.Pendencia(i.getPedidoId(),
                        i.getTipo() == br.com.cactusdigital.erp.loja.entity.TipoIntegracaoFinanceira.LANCAR ? "TITULO" : "CANCELAMENTO_TITULO",
                        i.getValor(), i.getSituacao(), i.getTentativas(), i.getUltimoErro()));
        return new SituacaoErpResponse(
                loja.getDepositoErpId(),
                loja.getClienteErpId(),
                varianteRepository.idsVinculadosAoErp(lojaId).size(),
                integracaoRepository.countByLojaIdAndSituacaoNot(lojaId, SituacaoIntegracao.ENVIADO)
                        + financeiraRepository.countByLojaIdAndSituacaoNot(lojaId, SituacaoIntegracao.ENVIADO),
                java.util.stream.Stream.concat(estoque, titulos).toList());
    }

    public SituacaoErpResponse sincronizar(Long lojaId) {
        Loja loja = buscarLoja(lojaId);
        if (loja.getDepositoErpId() == null && loja.getClienteErpId() == null) {
            throw new BusinessException(LojaVirtualErrorCode.LOJA_SEM_MODO_CANAL);
        }
        sincronizacao.sincronizarLoja(lojaId, loja.getDepositoErpId());
        return situacao(lojaId);
    }

    private Loja buscarLoja(Long id) {
        escopo.exigir(id);
        return lojaRepository.findById(id).orElseThrow(() -> NotFoundException.of("Loja", id));
    }

    private <T> T chamarErp(Supplier<T> chamada) {
        try {
            return chamada.get();
        } catch (RestClientException | org.springframework.security.oauth2.core.OAuth2AuthorizationException e) {
            throw new BusinessException(LojaVirtualErrorCode.ERP_INDISPONIVEL);
        }
    }
}
