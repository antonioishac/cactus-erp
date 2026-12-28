package br.com.cactuserp.pdv.service;

import java.util.Map;
import br.com.cactuserp.pdv.entity.PdvCaixa;
import br.com.cactuserp.pdv.entity.Produto;
import br.com.cactuserp.pdv.entity.TipoPagamento;
import br.com.cactuserp.pdv.repository.TipoPagamentoRepository;
import br.com.cactuserp.pdv.service.tef.VendaTefOrquestrador;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Regras do autoatendimento: o que o cliente pode passar sozinho e como pode pagar. */
@Service
public class QuiosqueService {

    /** Códigos NFC-e aceitos sem atendente: crédito, débito e PIX. */
    private static final Set<String> CODIGOS_SEM_DINHEIRO = Set.of("03", "04", "17");

    private static final int LIMITE_SEM_CODIGO = 60;

    public enum Situacao { LIBERADO, EXIGE_ATENDENTE, RECUSADO, NAO_ENCONTRADO }

    /** {@code EXIGE_ATENDENTE} traz produto e quantidade para lançar depois da liberação. */
    public record Leitura(Situacao situacao, Produto produto, BigDecimal quantidade, String mensagem) {}

    private final ProdutoService produtoService;
    private final BalancaService balancaService;
    private final TipoPagamentoRepository tipoPagamentoRepository;
    private final Set<Long> subgruposRestritos;

    public QuiosqueService(ProdutoService produtoService, BalancaService balancaService,
                           TipoPagamentoRepository tipoPagamentoRepository,
                           @Value("${cactus.pdv.quiosque.subgrupos-restritos:}") String subgruposRestritos) {
        this.produtoService = produtoService;
        this.balancaService = balancaService;
        this.tipoPagamentoRepository = tipoPagamentoRepository;
        this.subgruposRestritos = Arrays.stream(subgruposRestritos.split(","))
                .map(String::trim).filter(s -> !s.isEmpty()).map(Long::valueOf).collect(Collectors.toSet());
    }

    public Leitura ler(PdvCaixa caixa, String codigo) {
        String texto = codigo == null ? "" : codigo.trim();
        Optional<Produto> encontrado = buscar(texto);
        if (encontrado.isPresent()) {
            return escolher(caixa, encontrado.get());
        }
        // etiqueta de balança: o peso (ou preço) já vem no código
        return balancaService.tentarDecodificar(caixa, texto)
                .map(l -> avaliar(l.getProduto(), l.getQuantidade()))
                .orElseGet(() -> new Leitura(Situacao.NAO_ENCONTRADO, null, null,
                        "Produto não encontrado. Passe de novo ou chame o atendente."));
    }

    /** Produto tocado na lista ou achado pelo código: pesa se for o caso e aplica as mesmas restrições. */
    public Leitura escolher(PdvCaixa caixa, Produto produto) {
        if (!balancaService.vendidoPorPeso(produto)) {
            return avaliar(produto, BigDecimal.ONE);
        }
        return balancaService.lerPesoAoVivo(caixa)
                .filter(peso -> peso.signum() > 0)
                .map(peso -> avaliar(produto, peso))
                .orElseGet(() -> new Leitura(Situacao.RECUSADO, produto, null,
                        "Coloque o produto na balança ou chame o atendente."));
    }

    /** Produtos que o cliente escolhe por toque, sem leitor. */
    public List<Produto> produtosSemCodigo() {
        return produtoService.listarSemCodigoDeBarras(LIMITE_SEM_CODIGO);
    }

    /** Grupo de cada produto (abas do diálogo); quem não tem grupo só aparece em "Todos". */
    public Map<Long, String> categorias(List<Produto> produtos) {
        return produtoService.categoriasDe(produtos);
    }

    private Optional<Produto> buscar(String texto) {
        if (texto.isEmpty()) {
            return Optional.empty();
        }
        Optional<Produto> porCodigo = produtoService.buscarPorCodigo(texto);
        if (porCodigo.isPresent() || !texto.matches("\\d{1,9}")) {
            return porCodigo;
        }
        return produtoService.buscarPorCodigoBalanca(Integer.valueOf(texto));
    }

    private Leitura avaliar(Produto produto, BigDecimal quantidade) {
        if (produto.getValorVenda() == null || produto.getValorVenda().signum() <= 0) {
            return new Leitura(Situacao.RECUSADO, produto, null, "Produto sem preço. Chame o atendente.");
        }
        if (produto.exigeVerificacaoIdade()
                || (produto.getProdutoSubgrupo() != null && subgruposRestritos.contains(produto.getProdutoSubgrupo()))) {
            return new Leitura(Situacao.EXIGE_ATENDENTE, produto, quantidade,
                    "Venda restrita: o atendente precisa conferir a idade.");
        }
        return new Leitura(Situacao.LIBERADO, produto, quantidade, produto.getDescricaoPdv());
    }

    /** Formas que o cliente paga sozinho: cartão e PIX com TEF. Dinheiro e fiado ficam no caixa. */
    public List<TipoPagamento> formasDePagamento() {
        return tipoPagamentoRepository.findAll().stream()
                .filter(t -> VendaTefOrquestrador.ehTef(t) && CODIGOS_SEM_DINHEIRO.contains(t.getCodigoPagamentoNfce()))
                .toList();
    }
}
