package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.entity.Carrinho;
import br.com.cactusdigital.erp.loja.entity.ItemCarrinho;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.ProdutoLoja;
import br.com.cactusdigital.erp.loja.entity.VarianteProdutoLoja;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.frete.AgrupadorVolumes;
import br.com.cactusdigital.erp.loja.frete.ItemFrete;
import br.com.cactusdigital.erp.loja.frete.ProvedorFrete;
import br.com.cactusdigital.erp.loja.frete.ProvedorFrete.OpcaoFrete;
import br.com.cactusdigital.erp.loja.frete.VolumeFrete;
import br.com.cactusdigital.erp.loja.repository.CarrinhoRepository;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Cotação e validação de frete. O valor do frete do pedido é SEMPRE recalculado aqui no servidor a partir do CEP e
 * dos ITENS do carrinho (peso e dimensões → volumes) — o cliente só escolhe o código do serviço, nunca informa preço.
 *
 * <p>Peso e dimensões de cada item vêm de, na ordem, variante → produto → padrão da loja → padrão global (campo a campo).
 */
@Service
public class FreteService {

    public static final String RETIRADA_NA_LOJA = "RETIRADA_NA_LOJA";
    public static final String ENTREGA_BAIRRO = "ENTREGA_BAIRRO";
    /** Padrões globais (último fallback): 0,300 kg e caixa de 16 × 11 × 5 cm (cubagem menor que o peso). */
    static final BigDecimal PESO_PADRAO_KG = new BigDecimal("0.300");
    static final BigDecimal COMPRIMENTO_PADRAO_CM = new BigDecimal("16");
    static final BigDecimal LARGURA_PADRAO_CM = new BigDecimal("11");
    static final BigDecimal ALTURA_PADRAO_CM = new BigDecimal("5");

    private final CarrinhoRepository carrinhoRepository;
    private final LojaRepository lojaRepository;
    private final Map<String, ProvedorFrete> provedores;
    private final String provedorAtivo;
    private final FreteRegraService regras;
    private final EntregaService entrega;
    private final ConfiguracaoLojaService configuracao;
    private final CupomService cupomService;
    private final TransactionTemplate leitura;

    public FreteService(CarrinhoRepository carrinhoRepository, LojaRepository lojaRepository, List<ProvedorFrete> provedores,
            @Value("${cactus.loja.frete.provedor:SIMULADOR}") String provedorAtivo, FreteRegraService regras,
            ConfiguracaoLojaService configuracao, CupomService cupomService,
            EntregaService entrega, PlatformTransactionManager gerenciadorTransacao) {
        this.leitura = new TransactionTemplate(gerenciadorTransacao);
        this.leitura.setReadOnly(true);
        this.entrega = entrega;
        this.regras = regras;
        this.configuracao = configuracao;
        this.cupomService = cupomService;
        this.carrinhoRepository = carrinhoRepository;
        this.lojaRepository = lojaRepository;
        this.provedores = provedores.stream().collect(Collectors.toMap(ProvedorFrete::nome, Function.identity()));
        this.provedorAtivo = provedorAtivo;
    }

    /** {@code cupom}: código de cupom FRETE_GRATIS a simular (sem consumir uso); inválido ou de outro tipo é ignorado. */
    public List<OpcaoFrete> cotar(String tokenCarrinho, String cepDestino, String cupom, String bairro) {
        return comCotacoes(cotacoes -> {
            Carrinho carrinho = carrinhoRepository.findByToken(tokenCarrinho)
                    .orElseThrow(() -> NotFoundException.of("Carrinho", tokenCarrinho));
            return cotar(carrinho, cepDestino, cupom, bairro, cotacoes);
        });
    }

    /** Leitura em transação com o provedor consultado fora dela. */
    <T> T comCotacoes(Function<CotacoesFrete, T> operacao) {
        return CotacoesFrete.executar(leitura, operacao);
    }

    /** Opções para o carrinho: retirada na loja (grátis) + as do provedor. Exige CEP de 8 dígitos. */
    private List<OpcaoFrete> cotar(Carrinho carrinho, String cepDestino, String cupom, String bairro, CotacoesFrete cotacoes) {
        Loja loja = lojaRepository.findById(carrinho.getLojaId()).orElseThrow(() -> NotFoundException.of("Loja", carrinho.getLojaId()));
        List<ItemFrete> itens = new ArrayList<>();
        for (ItemCarrinho item : carrinho.getItens()) {
            itens.add(itemFrete(item.getVarianteProdutoLoja(), loja, item.getQuantidade(),
                    item.getPrecoUnitario().multiply(item.getQuantidade())));
        }
        Cotacao cotacao = consultar(loja, cepDestino, itens, cupom, bairro, cotacoes);
        List<OpcaoFrete> opcoes = new ArrayList<>();
        if (cotacao.retiradaAtiva()) {
            opcoes.add(retirada());
        }
        for (OpcaoFrete o : cotacao.doProvedor()) {
            opcoes.add(cotacao.gratis()
                    ? new OpcaoFrete(o.servico(), o.nome() + " (frete grátis)", BigDecimal.ZERO.setScale(2), o.prazoDias()) : o);
        }
        return opcoes;
    }

    /**
     * Cotação do provedor para os itens, sem carrinho (vitrine pública). As regras de frete grátis são as mesmas
     * do checkout, que recalcula tudo no servidor.
     */
    Cotacao consultar(Loja loja, String cepDestino, List<ItemFrete> itens, String cupom, String bairro, CotacoesFrete cotacoes) {
        var delivery = entrega.da(loja.getId());
        boolean somenteBairro = delivery.somenteBairro() && !delivery.bairros().isEmpty();
        String cep = somenteBairro ? (cepDestino == null ? "" : cepDestino.replaceAll("\\D", "")) : normalizarCep(cepDestino);
        ProvedorFrete provedor = provedores.get(provedorAtivo);
        if (provedor == null) {
            throw NotFoundException.of("Provedor de frete", provedorAtivo);
        }
        BigDecimal valor = itens.stream().map(ItemFrete::valorTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal limite = loja.getFreteGratisAcima();
        boolean porValor = limite != null && valor.compareTo(limite) >= 0;
        boolean porCupom = cupomService.concedeFreteGratis(loja.getId(), cupom, valor);
        List<VolumeFrete> volumes = AgrupadorVolumes.agrupar(itens);
        BigDecimal pesoCobravel = volumes.stream().map(VolumeFrete::pesoCobravelKg).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<OpcaoFrete> todas = new ArrayList<>();
        EntregaService.bairro(delivery.bairros(), bairro).ifPresent(b -> todas.add(
                new OpcaoFrete(ENTREGA_BAIRRO, "Entrega no bairro " + b.bairro(), b.taxa().setScale(2, RoundingMode.HALF_UP), 0)));
        if (!somenteBairro) {
            todas.addAll(cotacoes.de(provedor, cep, volumes));
            todas.addAll(regras.opcoes(loja.getId(), cep, pesoCobravel, valor));
        }
        // gratisPorCupom: o cupom foi o motivo; se o valor mínimo já zera o frete, o cupom não é contado como causa.
        boolean gratisPorCupom = porCupom && !porValor;
        return new Cotacao(cep, limite, porValor || porCupom, gratisPorCupom, todas, configuracao.da(loja.getId()).isRetiradaAtiva());
    }

    /** Peso/dimensões unitários do item: variante → produto → padrão da loja → padrão global, campo a campo. */
    public static ItemFrete itemFrete(VarianteProdutoLoja v, Loja loja, BigDecimal quantidade, BigDecimal valorTotal) {
        ProdutoLoja p = v.getProdutoLoja();
        return new ItemFrete(
                primeiro(v.getPesoKg(), p.getPesoKg(), loja.getPesoPadraoKg(), PESO_PADRAO_KG),
                primeiro(v.getComprimentoCm(), p.getComprimentoCm(), loja.getComprimentoPadraoCm(), COMPRIMENTO_PADRAO_CM),
                primeiro(v.getLarguraCm(), p.getLarguraCm(), loja.getLarguraPadraoCm(), LARGURA_PADRAO_CM),
                primeiro(v.getAlturaCm(), p.getAlturaCm(), loja.getAlturaPadraoCm(), ALTURA_PADRAO_CM),
                quantidade, valorTotal);
    }

    private static BigDecimal primeiro(BigDecimal... candidatos) {
        for (BigDecimal c : candidatos) {
            if (c != null && c.signum() > 0) {
                return c;
            }
        }
        throw new IllegalStateException("padrão global ausente");
    }

    /**
     * {@code doProvedor} inclui as regras de frete próprias da loja; {@code retiradaAtiva} vem da configuração da loja;
     * {@code gratis} vale por valor mínimo OU cupom; {@code gratisPorCupom} só quando o cupom FRETE_GRATIS foi o motivo
     * (falso quando o valor mínimo já zera o frete).
     */
    public record Cotacao(String cep, BigDecimal limiteGratis, boolean gratis, boolean gratisPorCupom, List<OpcaoFrete> doProvedor,
            boolean retiradaAtiva) {
    }

    public static OpcaoFrete retirada() {
        return new OpcaoFrete(RETIRADA_NA_LOJA, "Retirada na loja", BigDecimal.ZERO.setScale(2), 0);
    }

    /** Resolve o serviço escolhido no checkout; retirada dispensa CEP. Serviço inexistente → 422. */
    OpcaoFrete resolver(Carrinho carrinho, String servico, String cepDestino, String bairro, CotacoesFrete cotacoes) {
        if (RETIRADA_NA_LOJA.equals(servico)) {
            if (!configuracao.da(carrinho.getLojaId()).isRetiradaAtiva()) {
                throw new BusinessException(LojaVirtualErrorCode.FRETE_SERVICO_INVALIDO);
            }
            return new OpcaoFrete(RETIRADA_NA_LOJA, "Retirada na loja", BigDecimal.ZERO.setScale(2), 0);
        }
        return cotar(carrinho, cepDestino, null, bairro, cotacoes).stream()
                .filter(o -> o.servico().equals(servico))
                .findFirst()
                .orElseThrow(() -> new BusinessException(LojaVirtualErrorCode.FRETE_SERVICO_INVALIDO));
    }

    private static String normalizarCep(String cep) {
        String digitos = cep == null ? "" : cep.replaceAll("\\D", "");
        if (digitos.length() != 8) {
            throw new BusinessException(LojaVirtualErrorCode.FRETE_CEP_INVALIDO);
        }
        return digitos;
    }
}
