package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.dto.CotacaoFreteVitrineRequest;
import br.com.cactusdigital.erp.loja.dto.CotacaoFreteVitrineResponse;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.VarianteProdutoLoja;
import br.com.cactusdigital.erp.loja.frete.ItemFrete;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.VarianteProdutoLojaRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Cotação de frete pública (sem carrinho) para a página de produto e para o "simular frete" do carrinho. */
@Service
@RequiredArgsConstructor
public class VitrineFreteService {

    private final VitrineService vitrine;
    private final FreteService freteService;
    private final OfertaService ofertaService;
    private final VarianteProdutoLojaRepository varianteRepository;

    public CotacaoFreteVitrineResponse cotar(String subdominio, CotacaoFreteVitrineRequest request) {
        return freteService.comCotacoes(cotacoes -> cotar(subdominio, request, cotacoes));
    }

    private CotacaoFreteVitrineResponse cotar(String subdominio, CotacaoFreteVitrineRequest request, CotacoesFrete cotacoes) {
        Loja loja = vitrine.lojaAtiva(subdominio);
        List<Long> ids = request.itens().stream().map(CotacaoFreteVitrineRequest.Item::varianteId).distinct().toList();
        Map<Long, VarianteProdutoLoja> variantes = varianteRepository.findAllById(ids).stream()
                .filter(v -> v.getSituacao() == Situacao.ATIVO && v.getProdutoLoja().getSituacao() == Situacao.ATIVO
                        && loja.getId().equals(v.getProdutoLoja().getLojaId()))
                .collect(Collectors.toMap(VarianteProdutoLoja::getId, Function.identity()));
        BigDecimal subtotal = BigDecimal.ZERO;
        var horarios = ofertaService.horariosVigentes(loja.getId());
        List<ItemFrete> itens = new ArrayList<>();
        for (var item : request.itens()) {
            VarianteProdutoLoja v = variantes.get(item.varianteId());
            if (v == null) {
                throw NotFoundException.of("Variante", item.varianteId());
            }
            BigDecimal valorLinha = ofertaService.preco(v, horarios).min(v.getPrecoVenda()).multiply(item.quantidade());
            subtotal = subtotal.add(valorLinha);
            itens.add(FreteService.itemFrete(v, loja, item.quantidade(), valorLinha));
        }
        if (subtotal.signum() <= 0) {
            throw new BusinessException(LojaVirtualErrorCode.FRETE_CEP_INVALIDO);
        }
        var cotacao = freteService.consultar(loja, request.cep(), itens, request.cupom(), request.bairro(), cotacoes);
        List<CotacaoFreteVitrineResponse.Opcao> opcoes = new ArrayList<>();
        var retirada = FreteService.retirada();
        if (cotacao.retiradaAtiva()) {
            opcoes.add(new CotacaoFreteVitrineResponse.Opcao(retirada.servico(), retirada.nome(), retirada.valor(), retirada.valor(), 0, true, false));
        }
        for (var o : cotacao.doProvedor()) {
            BigDecimal valor = cotacao.gratis() ? BigDecimal.ZERO.setScale(2) : o.valor();
            opcoes.add(new CotacaoFreteVitrineResponse.Opcao(o.servico(), o.nome(), valor, o.valor(), o.prazoDias(), cotacao.gratis(), cotacao.gratisPorCupom()));
        }
        BigDecimal limite = cotacao.limiteGratis();
        BigDecimal falta = limite == null ? null : limite.subtract(subtotal).max(BigDecimal.ZERO);
        return new CotacaoFreteVitrineResponse(cotacao.cep(), subtotal.setScale(2, RoundingMode.HALF_UP), limite, falta, opcoes);
    }
}
