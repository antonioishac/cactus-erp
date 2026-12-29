package br.com.cactuserp.pdv.service;

import br.com.cactuserp.pdv.entity.PdvCaixa;
import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.PdvVendaDetalhe;
import br.com.cactuserp.pdv.entity.SimNao;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Comanda de cozinha/bar da venda direta e do quiosque, impressa depois da venda paga. Desligada por padrão
 * (mercado não tem cozinha); itens de mesa/comanda ficam de fora, pois saem pelo menu da conta.
 */
@Service
public class ComandaVendaService {

    private static final Logger LOGGER = LoggerFactory.getLogger(ComandaVendaService.class);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("dd/MM HH:mm");

    private final VendaService vendaService;
    private final ImpressaoService impressaoService;
    private final boolean habilitada;
    private final Set<Long> subgrupos;
    private final String impressora;

    public ComandaVendaService(VendaService vendaService, ImpressaoService impressaoService,
                               @Value("${cactus.pdv.comanda-venda.habilitada:false}") boolean habilitada,
                               @Value("${cactus.pdv.comanda-venda.subgrupos:}") String subgrupos,
                               @Value("${cactus.pdv.pedidos-loja.impressora-cozinha:}") String impressora) {
        this.vendaService = vendaService;
        this.impressaoService = impressaoService;
        this.habilitada = habilitada;
        this.subgrupos = Arrays.stream(subgrupos.split(","))
                .map(String::trim).filter(s -> !s.isEmpty()).map(Long::valueOf).collect(Collectors.toSet());
        this.impressora = impressora;
    }

    /** {@code false} só quando havia o que produzir e não saiu na impressora. Nunca lança. */
    public boolean imprimir(PdvCaixa caixa, PdvVendaCabecalho cupom) {
        if (!habilitada) return true;
        try {
            List<PdvVendaDetalhe> itens = paraProducao(vendaService.listarDetalhes(cupom), subgrupos);
            if (itens.isEmpty()) return true;
            EscPosBuilder b = new EscPosBuilder().inicializar();
            for (String s : linhas(cupom, itens, LocalDateTime.now())) b.linha(s);
            b.novaLinha().novaLinha().cortarPapel();
            return impressaoService.imprimirEm(caixa, impressora, b.build());
        } catch (RuntimeException e) {
            LOGGER.warn("Comanda de produção do cupom #{} não impressa: {}", cupom.getId(), e.toString());
            return false;
        }
    }

    /** Itens vivos da venda direta; sem subgrupos configurados, todos. */
    static List<PdvVendaDetalhe> paraProducao(List<PdvVendaDetalhe> itens, Set<Long> subgrupos) {
        return itens.stream()
                .filter(i -> i.getCancelado() != SimNao.S && i.getContaAbertaItem() == null)
                .filter(i -> subgrupos.isEmpty() || (i.getProduto().getProdutoSubgrupo() != null
                        && subgrupos.contains(i.getProduto().getProdutoSubgrupo())))
                .toList();
    }

    static List<String> linhas(PdvVendaCabecalho cupom, List<PdvVendaDetalhe> itens, LocalDateTime agora) {
        List<String> l = new ArrayList<>();
        l.add("PEDIDO " + cupom.getId());
        if (cupom.getNomeCliente() != null && !cupom.getNomeCliente().isBlank()) l.add(cupom.getNomeCliente());
        l.add(HORA.format(agora));
        l.add("-".repeat(PreContaFormatter.COLUNAS));
        for (PdvVendaDetalhe i : itens) {
            l.add(i.getQuantidade().stripTrailingZeros().toPlainString().replace('.', ',')
                    + " x " + i.comOpcoes(i.getProduto().getDescricaoPdv()));
        }
        return l;
    }
}
