package br.com.cactusdigital.erp.financeiro.service;

import br.com.cactusdigital.erp.financeiro.dto.EstornoRecebiveisVendaPdvRequest;
import br.com.cactusdigital.erp.financeiro.dto.EstornoRecebiveisVendaPdvResponse;
import br.com.cactusdigital.erp.financeiro.dto.RecebivelPdvPagamentoRequest;
import br.com.cactusdigital.erp.financeiro.dto.RecebiveisVendaPdvRequest;
import br.com.cactusdigital.erp.financeiro.dto.RecebiveisVendaPdvResponse;
import br.com.cactusdigital.erp.financeiro.entity.ModalidadeRecebivel;
import br.com.cactusdigital.erp.financeiro.entity.RecebivelCartao;
import br.com.cactusdigital.erp.financeiro.entity.SituacaoRecebivel;
import br.com.cactusdigital.erp.financeiro.entity.TaxaAdquirencia;
import br.com.cactusdigital.erp.financeiro.exception.FinanceiroErrorCode;
import br.com.cactusdigital.erp.financeiro.repository.RecebivelCartaoRepository;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gera e estorna os recebíveis de cartão/PIX das vendas do PDV (chamado pelo vendas-service, dentro da transação dele).
 *
 * <h3>Idempotência</h3>
 * Por parcela: {@code (pdvDispositivoId, tefTransacaoId, parcela)} — também garantida por UNIQUE no banco. Pagamento
 * sem TEF usa a chave derivada {@code R<registroDaVenda>-<ordem>}. Reentrega da mesma venda não duplica nada. O estorno
 * é idempotente porque só cancela o que ainda não está {@code CANCELADO}.
 *
 * <h3>Taxa e prazo</h3>
 * Vêm de {@link TaxaAdquirenciaService#resolver}; sem cadastro, taxa 0 e prazo padrão (crédito 30×n, débito D+1, PIX D+0).
 *
 * <h3>Estorno</h3>
 * Cancela todo recebível da venda, inclusive já {@code RECEBIDO}: a venda deixou de existir, então o valor recebido passa
 * a ser uma divergência a tratar com a adquirente (o {@code valorRecebido}/{@code dataRecebimento} ficam preservados no
 * registro para essa conferência). Contabilização do recebível ainda não é disparada (sem evento/regra contábil definidos).
 */
@Service
@RequiredArgsConstructor
public class RecebivelCartaoPdvService {

    private final RecebivelCartaoRepository repository;
    private final TaxaAdquirenciaService taxaService;
    private final CalculadoraRecebivelCartao calculadora;

    @Transactional
    public RecebiveisVendaPdvResponse gerar(RecebiveisVendaPdvRequest request) {
        int geradas = 0;
        int jaExistentes = 0;
        List<RecebivelCartao> novos = new ArrayList<>();
        for (RecebivelPdvPagamentoRequest pagamento : request.pagamentos()) {
            ModalidadeRecebivel modalidade = ModalidadeRecebivel.dePagamentoNfce(pagamento.codigoPagamentoNfce());
            if (modalidade == null) {
                throw new BusinessException(FinanceiroErrorCode.RECEBIVEL_FORMA_PAGAMENTO_INVALIDA,
                        "Forma de pagamento tPag " + pagamento.codigoPagamentoNfce() + " não gera recebível de cartão/PIX");
            }
            String chave = chaveTransacao(request.registroId(), pagamento);
            String bandeira = bandeiraDoRecebivel(pagamento.bandeira());
            TaxaAdquirencia taxa = taxaService.resolver(request.empresaId(), bandeira, modalidade).orElse(null);
            BigDecimal percentual = taxa != null ? taxa.getPercentualTaxa() : BigDecimal.ZERO;
            Integer prazo = taxa != null ? taxa.getPrazoDias() : null;

            var parcelas = calculadora.calcular(modalidade, pagamento.valor(), pagamento.parcelas(), request.dataVenda(), percentual, prazo);
            for (var parcela : parcelas) {
                if (repository.existsByPdvDispositivoIdAndTefTransacaoIdAndParcela(request.pdvDispositivoId(), chave, parcela.numero())) {
                    jaExistentes++;
                    continue;
                }
                novos.add(RecebivelCartao.builder()
                        .empresaId(request.empresaId())
                        .vendaRegistroId(request.registroId())
                        .pdvDispositivoId(request.pdvDispositivoId())
                        .tefTransacaoId(chave)
                        .parcela(parcela.numero())
                        .totalParcelas(parcelas.size())
                        .modalidade(modalidade)
                        .bandeira(bandeira)
                        .adquirente(vazioParaNulo(pagamento.adquirente()))
                        .nsu(vazioParaNulo(pagamento.nsu()))
                        .autorizacao(vazioParaNulo(pagamento.autorizacao()))
                        .descricao(truncar("Venda PDV " + (request.descricao() != null ? request.descricao() : request.registroId()), 150))
                        .dataVenda(request.dataVenda())
                        .dataVencimento(parcela.vencimento())
                        .valorBruto(parcela.bruto())
                        .percentualTaxa(percentual)
                        .valorTaxa(parcela.taxa())
                        .valorLiquido(parcela.liquido())
                        .build());
                geradas++;
            }
        }
        repository.saveAll(novos);
        return new RecebiveisVendaPdvResponse(geradas, jaExistentes);
    }

    @Transactional
    public EstornoRecebiveisVendaPdvResponse estornar(EstornoRecebiveisVendaPdvRequest request) {
        List<RecebivelCartao> ativos = repository.findByEmpresaIdAndVendaRegistroIdAndSituacaoNot(
                request.empresaId(), request.vendaRegistroId(), SituacaoRecebivel.CANCELADO);
        Instant agora = Instant.now();
        for (RecebivelCartao r : ativos) {
            r.setSituacao(SituacaoRecebivel.CANCELADO);
            r.setDataCancelamento(agora);
            r.setRegistroCancelamentoId(request.registroCancelamentoId());
        }
        repository.saveAll(ativos);
        return new EstornoRecebiveisVendaPdvResponse(ativos.size());
    }

    static String chaveTransacao(Long registroId, RecebivelPdvPagamentoRequest pagamento) {
        String tef = vazioParaNulo(pagamento.tefTransacaoId());
        return tef != null ? tef : "R" + registroId + "-" + pagamento.ordem();
    }

    private static String bandeiraDoRecebivel(String bandeira) {
        String v = vazioParaNulo(bandeira);
        return v == null ? null : TaxaAdquirencia.normalizarBandeira(v);
    }

    private static String vazioParaNulo(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String truncar(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
