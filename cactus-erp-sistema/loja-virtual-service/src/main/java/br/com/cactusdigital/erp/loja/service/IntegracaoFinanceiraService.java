package br.com.cactusdigital.erp.loja.service;

import java.math.BigDecimal;
import br.com.cactusdigital.erp.loja.entity.FormaPagamentoLoja;
import br.com.cactusdigital.erp.loja.entity.IntegracaoFinanceira;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.Pedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoIntegracao;
import br.com.cactusdigital.erp.loja.entity.TipoIntegracaoFinanceira;
import br.com.cactusdigital.erp.loja.repository.IntegracaoFinanceiraRepository;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import java.time.LocalDate;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Outbox dos títulos da venda online, gravada na mesma transação do pedido. */
@Service
@RequiredArgsConstructor
public class IntegracaoFinanceiraService {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    private final IntegracaoFinanceiraRepository repository;
    private final LojaRepository lojaRepository;

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarVenda(Pedido pedido) {
        Loja loja = lojaRepository.findById(pedido.getLojaId()).orElseThrow();
        if (loja.getClienteErpId() == null || loja.getEmpresaId() == null || pedido.getValorTotal().signum() <= 0) {
            return;
        }
        LocalDate hoje = LocalDate.now(FUSO);
        salvarNovo(loja, pedido, TipoIntegracaoFinanceira.LANCAR, hoje);
        if (loja.getDepositoErpId() != null && loja.vinculoVenda().completo()) {
            salvarNovo(loja, pedido, TipoIntegracaoFinanceira.VENDA, hoje);
        }
    }

    private void salvarNovo(Loja loja, Pedido pedido, TipoIntegracaoFinanceira tipo, LocalDate hoje) {
        repository.save(IntegracaoFinanceira.builder()
                .lojaId(loja.getId())
                .pedidoId(pedido.getId())
                .tipo(tipo)
                .empresaId(loja.getEmpresaId())
                .clienteErpId(loja.getClienteErpId())
                .valor(pedido.getValorTotal())
                .dataEmissao(hoje)
                .dataVencimento(hoje.plusDays(diasParaReceber(pedido.getFormaPagamento())))
                .situacao(SituacaoIntegracao.PENDENTE)
                .build());
    }

    /** Dinheiro conferido no acerto com o entregador: baixa o título já existente, uma vez por pedido. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarRecebimento(Pedido pedido, Long contaBancariaId) {
        if (repository.findByPedidoIdAndTipo(pedido.getId(), TipoIntegracaoFinanceira.BAIXAR).isPresent()) {
            return;
        }
        repository.findByPedidoIdAndTipo(pedido.getId(), TipoIntegracaoFinanceira.LANCAR).ifPresent(titulo -> {
            IntegracaoFinanceira baixa = copiar(titulo, TipoIntegracaoFinanceira.BAIXAR, pedido.getValorTotal());
            baixa.setContaBancariaId(contaBancariaId);
            baixa.setDataEmissao(LocalDate.now(FUSO));
            repository.save(baixa);
        });
    }

    /** Taxa paga ao entregador no acerto: saída no financeiro, uma vez por pedido. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarTaxaEntregador(Pedido pedido, Long contaBancariaId) {
        BigDecimal taxa = pedido.getValorFrete();
        if (taxa == null || taxa.signum() <= 0
                || repository.findByPedidoIdAndTipo(pedido.getId(), TipoIntegracaoFinanceira.TAXA_ENTREGADOR).isPresent()) {
            return;
        }
        Loja loja = lojaRepository.findById(pedido.getLojaId()).orElseThrow();
        if (loja.getEmpresaId() == null) {
            return;
        }
        LocalDate hoje = LocalDate.now(FUSO);
        repository.save(IntegracaoFinanceira.builder()
                .lojaId(loja.getId())
                .pedidoId(pedido.getId())
                .tipo(TipoIntegracaoFinanceira.TAXA_ENTREGADOR)
                .empresaId(loja.getEmpresaId())
                // coluna obrigatória; a saída de caixa não tem cliente
                .clienteErpId(loja.getClienteErpId() == null ? 0L : loja.getClienteErpId())
                .valor(taxa)
                .contaBancariaId(contaBancariaId)
                .dataEmissao(hoje)
                .dataVencimento(hoje)
                .situacao(SituacaoIntegracao.PENDENTE)
                .build());
    }

    /** Devolução parcial: o título passa a valer {@code novoValor}. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarReducao(Pedido pedido, BigDecimal novoValor) {
        // a venda é enfileirada mesmo sem ter sido enviada: o ajuste segue depois dela
        repository.findByPedidoIdAndTipo(pedido.getId(), TipoIntegracaoFinanceira.VENDA)
                .ifPresent(venda -> repository.save(copiar(venda, TipoIntegracaoFinanceira.REDUZIR_VENDA, novoValor)));
        repository.findByPedidoIdAndTipo(pedido.getId(), TipoIntegracaoFinanceira.LANCAR).ifPresent(titulo -> {
            boolean certamenteNaoLancado = titulo.getSituacao() == SituacaoIntegracao.PENDENTE && titulo.getTentativas() == 0;
            if (certamenteNaoLancado) {
                titulo.setValor(novoValor);
                return;
            }
            repository.save(copiar(titulo, TipoIntegracaoFinanceira.REDUZIR, novoValor));
        });
    }

    /** Pedido cancelado ou devolvido: o título deixa de existir. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarCancelamento(Pedido pedido) {
        repository.findByPedidoIdAndTipo(pedido.getId(), TipoIntegracaoFinanceira.BAIXAR)
                .filter(b -> b.getSituacao() != SituacaoIntegracao.ENVIADO && b.getTentativas() == 0)
                .ifPresent(repository::delete);
        cancelar(pedido, TipoIntegracaoFinanceira.LANCAR, TipoIntegracaoFinanceira.CANCELAR);
        cancelar(pedido, TipoIntegracaoFinanceira.VENDA, TipoIntegracaoFinanceira.CANCELAR_VENDA);
    }

    private void cancelar(Pedido pedido, TipoIntegracaoFinanceira lancamento, TipoIntegracaoFinanceira estorno) {
        repository.findByPedidoIdAndTipo(pedido.getId(), lancamento).ifPresent(titulo -> {
            boolean certamenteNaoLancado = titulo.getSituacao() == SituacaoIntegracao.REJEITADO
                    || (titulo.getSituacao() == SituacaoIntegracao.PENDENTE && titulo.getTentativas() == 0);
            if (certamenteNaoLancado) {
                repository.delete(titulo);
                return;
            }
            repository.save(copiar(titulo, estorno, titulo.getValor()));
        });
    }

    private static IntegracaoFinanceira copiar(IntegracaoFinanceira origem, TipoIntegracaoFinanceira tipo,
            BigDecimal valor) {
        return IntegracaoFinanceira.builder()
                .lojaId(origem.getLojaId())
                .pedidoId(origem.getPedidoId())
                .tipo(tipo)
                .empresaId(origem.getEmpresaId())
                .clienteErpId(origem.getClienteErpId())
                .valor(valor)
                .dataEmissao(origem.getDataEmissao())
                .dataVencimento(origem.getDataVencimento())
                .situacao(SituacaoIntegracao.PENDENTE)
                .build();
    }

    /** Prazo usual de repasse do provedor; o título pode ser ajustado no financeiro. */
    private static int diasParaReceber(FormaPagamentoLoja forma) {
        return switch (forma) {
            case PIX -> 1;
            case BOLETO -> 2;
            case CARTAO_CREDITO -> 30;
            case DINHEIRO -> 0;
            case MAQUININHA -> 1;
        };
    }
}
