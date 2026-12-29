package br.com.cactuserp.pdv.service;

import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.entity.ContaAberta;
import br.com.cactuserp.pdv.entity.ContaAbertaItem;
import br.com.cactuserp.pdv.entity.ContaAbertaParte;
import br.com.cactuserp.pdv.entity.StatusParteConta;
import br.com.cactuserp.pdv.repository.ContaAbertaParteRepository;
import java.math.BigDecimal;
import br.com.cactuserp.pdv.entity.OrigemVenda;
import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.PdvVendaDetalhe;
import br.com.cactuserp.pdv.entity.SimNao;
import br.com.cactuserp.pdv.entity.SituacaoItemConta;
import br.com.cactuserp.pdv.entity.TipoContaAberta;
import br.com.cactuserp.pdv.repository.PdvVendaCabecalhoRepository;
import br.com.cactuserp.pdv.repository.PdvVendaDetalheRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * Orquestra a importação de uma {@link ContaAberta} (mesa/comanda/delivery)
 * para o cupom de venda do PDV.
 *
 * <p>Esta classe coordena 4 services existentes para fazer o trabalho:
 * <ul>
 *   <li>{@link VendaService} — abre cupom + adiciona itens</li>
 *   <li>{@link ContaAbertaService} — muda status da conta + vincula</li>
 *   <li>{@link SessaoPdv} — guarda referência do cupom ativo</li>
 *   <li>Repositórios — atualizam os campos de rastreabilidade no cupom</li>
 * </ul>
 *
 * <h3>Ciclo completo</h3>
 * <pre>
 *  importarParaCupom(conta):
 *    1. abre/reusa cupom no PDV
 *    2. seta origem (M/C/D) + idContaAberta no cupom
 *    3. pra cada item ativo da conta, chama vendaService.adicionarItem
 *    4. ENRIQUECE cada PdvVendaDetalhe com idContaAbertaItem
 *    5. muda conta pra status E
 *
 *  liberarSeImportada(cupom):
 *    - chamado quando cupom é cancelado
 *    - se cupom tem contaAberta vinculada, libera (E → A)
 *
 *  vincularAposFinalizar(cupom):
 *    - chamado após VendaService.finalizarVenda
 *    - se cupom tem contaAberta vinculada, marca como F
 * </pre>
 */
@Service
@Transactional(readOnly = true)
public class IntegracaoContaPdvService {

    private static final Logger LOGGER = LoggerFactory.getLogger(IntegracaoContaPdvService.class);

    private final VendaService vendaService;
    private final OfertaPdvService ofertaService;
    private final ContaAbertaService contaService;
    private final SessaoPdv sessaoPdv;
    private final PdvVendaCabecalhoRepository cabecalhoRepository;
    private final PdvVendaDetalheRepository detalheRepository;
    private final DivisaoContaService divisaoService;
    private final DescontoAcrescimoService descontoAcrescimoService;
    private final ContaAbertaParteRepository parteRepository;

    public IntegracaoContaPdvService(VendaService vendaService,
                                     OfertaPdvService ofertaService,
                                     ContaAbertaService contaService,
                                     SessaoPdv sessaoPdv,
                                     PdvVendaCabecalhoRepository cabecalhoRepository,
                                     PdvVendaDetalheRepository detalheRepository,
                                     DivisaoContaService divisaoService,
                                     DescontoAcrescimoService descontoAcrescimoService,
                                     ContaAbertaParteRepository parteRepository) {
        this.divisaoService = divisaoService;
        this.descontoAcrescimoService = descontoAcrescimoService;
        this.parteRepository = parteRepository;
        this.vendaService = vendaService;
        this.ofertaService = ofertaService;
        this.contaService = contaService;
        this.sessaoPdv = sessaoPdv;
        this.cabecalhoRepository = cabecalhoRepository;
        this.detalheRepository = detalheRepository;
    }

    // ====================================================================
    //  IMPORTAR — chamado quando operador confirma F8 na tela de busca
    // ====================================================================

    /**
     * Importa todos os itens ATIVOS da conta para o cupom de venda atual.
     *
     * <p>Se não há cupom aberto, abre um novo. Os itens são adicionados
     * via {@link VendaService#adicionarItem} (que já trata snapshot,
     * agrupamento, faixa de preço, histórico).
     *
     * <p>Após adicionar todos os itens, enriquece o PDV_VENDA_DETALHE
     * com o ID original do CONTA_ABERTA_ITEM (rastreabilidade granular)
     * e marca a conta como E (em atendimento).
     *
     * @param contaId id da conta a importar
     * @return cupom resultante (com os itens importados)
     * @throws IllegalStateException se conta não pode ser importada
     */
    @Transactional
    public PdvVendaCabecalho importarParaCupom(Long contaId) {
        ContaAberta conta = contaService.buscarComItens(contaId)
                .orElseThrow(() -> new IllegalStateException(
                        "Conta #" + contaId + " não encontrada."));

        if (!conta.estaAberta()) {
            throw new IllegalStateException(
                    "Conta #" + contaId + " não está aberta (status: "
                            + conta.getStatus() + ").");
        }
        // partes E/V recebidas precisam fechar exatamente com o restante; parte em atendimento bloqueia
        divisaoService.validarFechamento(conta);

        // só itens ativos e ainda livres (os alocados a partes por itens já saíram em cupom próprio)
        List<ContaAbertaItem> itensAtivos = new ArrayList<>();
        for (ContaAbertaItem it : conta.getItens()) {
            if (it.estaAtivoELivre()) {
                itensAtivos.add(it);
            }
        }
        if (itensAtivos.isEmpty()) {
            throw new IllegalStateException(
                    "Conta #" + contaId + " não possui itens ativos para importar.");
        }

        PdvVendaCabecalho cupom = montarCupom(conta, itensAtivos, divisaoService.servicoDoCupomFinal(conta));
        contaService.marcarEmAtendimento(conta);
        LOGGER.info("Conta #{} ({}) importada para cupom #{} — {} item(ns)",
                conta.getId(), conta.getTipo(), cupom.getId(), itensAtivos.size());
        return cupom;
    }

    /**
     * Importa só os itens de UMA parte (divisão por itens) para um cupom próprio. A conta continua aberta; a parte
     * fica em atendimento até o cupom finalizar (faturada) ou ser cancelado (volta a pendente).
     */
    @Transactional
    public PdvVendaCabecalho importarParteParaCupom(Long parteId) {
        ContaAbertaParte parte = parteRepository.findById(parteId)
                .orElseThrow(() -> new IllegalStateException("Parte #" + parteId + " não encontrada."));
        ContaAberta conta = contaService.buscarComItens(parte.getContaAberta().getId()).orElseThrow();
        if (!conta.estaAberta()) {
            throw new IllegalStateException("A conta não está aberta (status: " + conta.getStatus() + ").");
        }
        if (!parte.ehPorItens() || parte.getStatus() != StatusParteConta.P) {
            throw new IllegalStateException("A parte não está pendente para ir ao caixa.");
        }
        List<ContaAbertaItem> itens = new ArrayList<>();
        for (ContaAbertaItem it : conta.getItens()) {
            if (parte.getId().equals(it.getIdContaAbertaParte()) && it.getSituacao() == SituacaoItemConta.A) {
                itens.add(it);
            }
        }
        if (itens.isEmpty()) {
            throw new IllegalStateException("A parte não possui itens ativos.");
        }
        PdvVendaCabecalho cupom = montarCupom(conta, itens, parte.getValorServico());
        divisaoService.marcarEmAtendimento(parte, cupom.getId());
        LOGGER.info("Parte #{} da conta #{} importada para cupom #{} — {} item(ns)",
                parte.getId(), conta.getId(), cupom.getId(), itens.size());
        return cupom;
    }

    /** Núcleo comum: abre/reusa o cupom, vincula a conta, lança os itens e a taxa de serviço. */
    private PdvVendaCabecalho montarCupom(ContaAberta conta, List<ContaAbertaItem> itens, BigDecimal servico) {
        if (!sessaoPdv.movimentoEstaAberto()) {
            throw new IllegalStateException(
                    "Não há movimento de caixa aberto. Abra o movimento antes de importar.");
        }
        PdvVendaCabecalho cupom = sessaoPdv.getCupomAtivoOuNulo();
        if (cupom == null) {
            cupom = vendaService.abrirCupomSeNaoExistir(sessaoPdv.getMovimentoAtivo());
            sessaoPdv.setCupomAtivo(cupom);
        }
        Long cupomId = cupom.getId();
        cupom = cabecalhoRepository.findById(cupomId)
                .orElseThrow(() -> new IllegalStateException("Cupom #" + cupomId + " sumiu."));
        cupom.setOrigemVenda(toOrigemVenda(conta.getTipo()));
        cupom.setContaAberta(conta);
        cupom = cabecalhoRepository.save(cupom);

        for (ContaAbertaItem itemOrigem : itens) {
            var opcoes = new OpcaoProdutoService.Selecao(itemOrigem.getValorOpcoes(),
                    itemOrigem.getTextoOpcoes() == null ? "" : itemOrigem.getTextoOpcoes());
            VendaService.ResultadoAdicaoItem result = opcoes.escolhida()
                    ? vendaService.adicionarItemComOpcoes(cupom, itemOrigem.getProduto(), itemOrigem.getQuantidade(),
                            opcoes)
                    : vendaService.adicionarItem(cupom, itemOrigem.getProduto(), itemOrigem.getQuantidade());
            PdvVendaDetalhe detalhe = result.getDetalhe();
            if (detalhe.getContaAbertaItem() == null) {
                PdvVendaDetalhe gerenciado = detalheRepository.findById(detalhe.getId()).orElse(null);
                if (gerenciado != null) {
                    gerenciado.setContaAbertaItem(itemOrigem);
                    detalheRepository.save(gerenciado);
                }
            }
        }
        // a conta já foi apresentada e pode estar parcialmente paga: combo/leve-pague não muda o total dela
        ofertaService.retirar(cupom);
        // taxa de serviço entra como acréscimo rateado nos itens (mantém total do cupom = total da conta/parte)
        if (servico != null && servico.signum() > 0) {
            descontoAcrescimoService.aplicarTaxaServico(cupom, servico,
                    d -> d.getContaAbertaItem() == null || d.getContaAbertaItem().pagaTaxaServico());
        }
        sessaoPdv.setCupomAtivo(cupom);
        return cupom;
    }

    // ====================================================================
    //  HOOKS — chamados pelos fluxos existentes do PDV
    // ====================================================================

    /**
     * Chamado quando o cupom é cancelado (F2) ou operador desiste do
     * pagamento. Se o cupom veio de uma conta importada, libera a conta
     * de volta pra A (Aberta) — garçom pode continuar lançando itens.
     *
     * <p>Idempotente: se cupom não tem conta vinculada, não faz nada.
     */
    @Transactional
    public void liberarSeImportada(PdvVendaCabecalho cupom) {
        if (cupom == null) return;
        ContaAberta conta = cupom.getContaAberta();
        if (conta == null) return;
        if (divisaoService.liberarParteDoCupom(cupom.getId())) {
            LOGGER.info("Parte da conta #{} voltou a pendente (cupom #{} cancelado)", conta.getId(), cupom.getId());
            return;
        }
        contaService.liberarConta(contaService.buscarComItens(conta.getId()).orElseThrow());
        LOGGER.info("Conta #{} liberada (cupom #{} cancelado)",
                conta.getId(), cupom.getId());
    }

    /**
     * Chamado após VendaService.finalizarVenda. Se o cupom veio de conta
     * importada, marca a conta como F (Fechada) e vincula.
     *
     * <p>Idempotente: se cupom não tem conta vinculada, não faz nada.
     */
    @Transactional
    public void vincularAposFinalizar(PdvVendaCabecalho cupom) {
        if (cupom == null) return;
        ContaAberta conta = cupom.getContaAberta();
        if (conta == null) return;
        if (divisaoService.faturarParteDoCupom(cupom.getId(), sessaoPdv.getOperadorAtual())) {
            return;
        }
        divisaoService.faturarPartesParciais(conta.getId(), cupom.getId());
        // o cupom pode vir desanexado (conta é proxy preguiçoso): recarrega a conta pelo id
        conta = contaService.buscarComItens(conta.getId()).orElseThrow();
        contaService.vincularVendaConcluida(conta, cupom.getId(),
                sessaoPdv.getOperadorAtual());
        LOGGER.info("Conta #{} fechada (vinculada à venda #{})",
                conta.getId(), cupom.getId());
    }

    // ====================================================================
    //  Helpers
    // ====================================================================

    private OrigemVenda toOrigemVenda(TipoContaAberta tipo) {
        switch (tipo) {
            case M: return OrigemVenda.M;
            case C: return OrigemVenda.C;
            case D: return OrigemVenda.D;
            default: throw new IllegalArgumentException("Tipo desconhecido: " + tipo);
        }
    }
}