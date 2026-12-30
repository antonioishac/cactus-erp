package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.OfertaDtos.ItemVitrine;
import br.com.cactusdigital.erp.loja.dto.OfertaDtos.Request;
import br.com.cactusdigital.erp.loja.dto.OfertaDtos.Response;
import br.com.cactusdigital.erp.loja.dto.OfertaDtos.Vitrine;
import br.com.cactusdigital.erp.loja.entity.ItemCarrinho;
import br.com.cactusdigital.erp.loja.entity.ItemCombo;
import br.com.cactusdigital.erp.loja.entity.OfertaLoja;
import br.com.cactusdigital.erp.loja.entity.TipoOferta;
import br.com.cactusdigital.erp.loja.entity.VarianteProdutoLoja;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.CategoriaLojaRepository;
import br.com.cactusdigital.erp.loja.repository.OfertaLojaRepository;
import br.com.cactusdigital.erp.loja.repository.ProdutoLojaRepository;
import br.com.cactusdigital.erp.loja.repository.VarianteProdutoLojaRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Ofertas de delivery. Todo preço sai daqui e das variantes: nada do que o cliente envia é considerado. */
@Service
@RequiredArgsConstructor
public class OfertaService {

    private final OfertaLojaRepository repository;
    private final VarianteProdutoLojaRepository varianteRepository;
    private final ProdutoLojaRepository produtoRepository;
    private final CategoriaLojaRepository categoriaRepository;
    private final EscopoLoja escopo;
    private final OpcaoProdutoService opcaoService;

    @Value("${loja.horario.fuso:America/Sao_Paulo}")
    private String fuso;

    /** Desconto dos combos completos presentes no carrinho e o nome de cada um aplicado. */
    public record Combos(BigDecimal desconto, List<String> nomes) {
    }

    @Transactional(readOnly = true)
    public List<Response> listar(Long lojaId) {
        Long id = escopo.resolver(lojaId);
        return (id == null ? repository.findAll() : repository.findByLojaIdOrderByNomeAsc(id)).stream()
                .map(OfertaService::resposta).toList();
    }

    @Transactional
    public Response criar(Request request) {
        escopo.exigir(request.lojaId());
        OfertaLoja oferta = OfertaLoja.builder().lojaId(request.lojaId()).build();
        aplicar(oferta, request);
        return resposta(repository.save(oferta));
    }

    @Transactional
    public Response atualizar(Long id, Request request) {
        OfertaLoja oferta = buscar(id);
        aplicar(oferta, request);
        return resposta(oferta);
    }

    @Transactional
    public Response alterarSituacao(Long id, Situacao situacao) {
        OfertaLoja oferta = buscar(id);
        oferta.setSituacao(situacao);
        return resposta(oferta);
    }

    /** Ofertas por horário em vigor agora. */
    @Transactional(readOnly = true)
    public List<OfertaLoja> horariosVigentes(Long lojaId) {
        LocalDateTime agora = agora();
        return repository.findByLojaIdAndSituacaoOrderByNomeAsc(lojaId, Situacao.ATIVO).stream()
                .filter(o -> o.getTipo() == TipoOferta.HORARIO && o.vigente(agora))
                .toList();
    }

    /** Preço promocional em vigor: o cadastrado na variante ou o do horário, o que for menor (não acumulam). */
    public BigDecimal promocional(VarianteProdutoLoja v, List<OfertaLoja> vigentes) {
        BigDecimal preco = v.getPrecoPromocional();
        for (OfertaLoja o : vigentes) {
            if (o.getProdutoLojaId() != null && !o.getProdutoLojaId().equals(v.getProdutoLoja().getId())
                    || o.getCategoriaLojaId() != null
                            && !o.getCategoriaLojaId().equals(v.getProdutoLoja().getCategoriaLoja().getId())) {
                continue;
            }
            BigDecimal noHorario = v.getPrecoVenda().multiply(BigDecimal.valueOf(100).subtract(o.getDescontoPercentual()))
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            preco = preco == null ? noHorario : preco.min(noHorario);
        }
        return preco;
    }

    /** Preço cobrado pela unidade, sem os acréscimos de opções. */
    public BigDecimal preco(VarianteProdutoLoja v, List<OfertaLoja> vigentes) {
        BigDecimal promocional = promocional(v, vigentes);
        return promocional != null ? promocional : v.getPrecoVenda();
    }

    @Transactional(readOnly = true)
    public Combos combos(Long lojaId, List<ItemCarrinho> itens) {
        LocalDateTime agora = agora();
        List<OfertaLoja> ativas = repository.findByLojaIdAndSituacaoOrderByNomeAsc(lojaId, Situacao.ATIVO).stream()
                .filter(o -> o.vigente(agora)).toList();
        List<OfertaLoja> horarios = ativas.stream().filter(o -> o.getTipo() == TipoOferta.HORARIO).toList();
        Map<Long, BigDecimal> restante = new HashMap<>();
        Map<Long, BigDecimal> precos = new HashMap<>();
        for (ItemCarrinho item : itens) {
            var v = item.getVarianteProdutoLoja();
            restante.merge(v.getId(), item.getQuantidade(), BigDecimal::add);
            precos.put(v.getId(), preco(v, horarios));
        }
        record Candidato(OfertaLoja combo, BigDecimal ganho) {
        }
        // Combos que disputam o mesmo item: o de maior desconto leva primeiro.
        List<Candidato> candidatos = ativas.stream()
                .filter(o -> o.getTipo() != TipoOferta.HORARIO
                        && o.getItens().stream().allMatch(i -> precos.containsKey(i.varianteId())))
                .map(o -> new Candidato(o, ganho(o, precos)))
                .filter(c -> c.ganho().signum() > 0)
                .sorted(Comparator.comparing(Candidato::ganho).reversed())
                .toList();
        BigDecimal total = BigDecimal.ZERO.setScale(2);
        List<String> nomes = new ArrayList<>();
        for (Candidato c : candidatos) {
            int vezes = c.combo().getItens().stream()
                    .mapToInt(i -> restante.get(i.varianteId())
                            .divideToIntegralValue(BigDecimal.valueOf(i.quantidade())).intValue())
                    .min().orElse(0);
            if (vezes <= 0) {
                continue;
            }
            for (ItemCombo i : c.combo().getItens()) {
                restante.merge(i.varianteId(), BigDecimal.valueOf((long) i.quantidade() * vezes).negate(), BigDecimal::add);
            }
            total = total.add(c.ganho().multiply(BigDecimal.valueOf(vezes)).setScale(2, RoundingMode.HALF_UP));
            nomes.add(vezes > 1 ? vezes + "x " + c.combo().getNome() : c.combo().getNome());
        }
        return new Combos(total, nomes);
    }

    /** Ofertas para anunciar: preço por horário (mesmo fora da janela) e combos disponíveis agora. */
    @Transactional(readOnly = true)
    public List<Vitrine> vitrine(Long lojaId) {
        LocalDateTime agora = agora();
        List<OfertaLoja> ativas = repository.findByLojaIdAndSituacaoOrderByNomeAsc(lojaId, Situacao.ATIVO).stream()
                .filter(o -> o.getDataFim() == null || !o.getDataFim().isBefore(agora.toLocalDate().minusDays(1)))
                .toList();
        List<OfertaLoja> horarios = ativas.stream()
                .filter(o -> o.getTipo() == TipoOferta.HORARIO && o.vigente(agora)).toList();
        Map<Long, VarianteProdutoLoja> variantes = varianteRepository
                .findAllById(ativas.stream().flatMap(o -> o.getItens().stream()).map(ItemCombo::varianteId).distinct().toList())
                .stream()
                .filter(v -> v.getSituacao() == Situacao.ATIVO && v.getProdutoLoja().getSituacao() == Situacao.ATIVO
                        && v.getEstoqueDisponivel().signum() > 0)
                .collect(Collectors.toMap(VarianteProdutoLoja::getId, v -> v));
        List<Vitrine> resultado = new ArrayList<>();
        for (OfertaLoja o : ativas) {
            if (o.getTipo() == TipoOferta.HORARIO) {
                resultado.add(new Vitrine(o.getId(), o.getTipo(), o.getNome(), o.vigente(agora), o.dias(), o.getHoraInicio(),
                        o.getHoraFim(), o.getDescontoPercentual(), escopoNome(o), null, null, List.of()));
                continue;
            }
            // Leve X pague Y aparece só no carrinho: a vitrine ainda não tem cartão para ele.
            if (o.getTipo() == TipoOferta.LEVE_PAGUE) {
                continue;
            }
            if (!o.vigente(agora) || !o.getItens().stream().allMatch(i -> variantes.containsKey(i.varianteId()))) {
                continue;
            }
            BigDecimal normal = o.getItens().stream()
                    .map(i -> preco(variantes.get(i.varianteId()), horarios).multiply(BigDecimal.valueOf(i.quantidade())))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            if (normal.compareTo(o.getPrecoCombo()) <= 0) {
                continue;
            }
            resultado.add(new Vitrine(o.getId(), o.getTipo(), o.getNome(), true, o.dias(), o.getHoraInicio(), o.getHoraFim(),
                    null, null, o.getPrecoCombo(), normal, o.getItens().stream().map(i -> {
                        var v = variantes.get(i.varianteId());
                        return new ItemVitrine(v.getId(), v.getProdutoLoja().getId(), v.getProdutoLoja().getNome(), v.getSku(),
                                i.quantidade(),
                                exigeOpcao(v.getProdutoLoja().getId()));
                    }).toList()));
        }
        return resultado;
    }

    /** Produto que não entra no carrinho sem escolher opção: o cliente precisa passar pela tela dele. */
    private boolean exigeOpcao(Long produtoId) {
        return opcaoService.publicas(produtoId).stream().anyMatch(g -> g.minEscolhas() > 0);
    }

    /** Quanto uma aplicação da oferta abate. */
    private static BigDecimal ganho(OfertaLoja o, Map<Long, BigDecimal> precos) {
        if (o.getTipo() == TipoOferta.LEVE_PAGUE) {
            ItemCombo item = o.getItens().get(0);
            return precos.get(item.varianteId()).multiply(BigDecimal.valueOf(item.quantidade() - o.getPagueQuantidade()));
        }
        return o.getItens().stream()
                .map(i -> precos.get(i.varianteId()).multiply(BigDecimal.valueOf(i.quantidade())))
                .reduce(BigDecimal.ZERO, BigDecimal::add).subtract(o.getPrecoCombo());
    }

    private String escopoNome(OfertaLoja o) {
        if (o.getProdutoLojaId() != null) {
            return produtoRepository.findById(o.getProdutoLojaId()).map(p -> p.getNome()).orElse(null);
        }
        return o.getCategoriaLojaId() == null ? null
                : categoriaRepository.findById(o.getCategoriaLojaId()).map(c -> c.getNome()).orElse(null);
    }

    private LocalDateTime agora() {
        return LocalDateTime.now(ZoneId.of(fuso));
    }

    private OfertaLoja buscar(Long id) {
        OfertaLoja oferta = repository.findById(id).orElseThrow(() -> NotFoundException.of("Oferta", id));
        escopo.exigir(oferta.getLojaId());
        return oferta;
    }

    private void aplicar(OfertaLoja o, Request r) {
        Long lojaId = o.getLojaId();
        if ((r.horaInicio() == null) != (r.horaFim() == null)
                || r.dataInicio() != null && r.dataFim() != null && r.dataFim().isBefore(r.dataInicio())) {
            throw invalida("Informe o horário de início e de fim, e um período válido.");
        }
        boolean combo = r.tipo() == TipoOferta.COMBO;
        boolean levePague = r.tipo() == TipoOferta.LEVE_PAGUE;
        List<ItemCombo> itens = !combo && !levePague || r.itens() == null ? List.of() : r.itens();
        if (combo || levePague) {
            if (combo && (r.precoCombo() == null || itens.stream().mapToInt(ItemCombo::quantidade).sum() < 2
                    || itens.stream().map(ItemCombo::varianteId).distinct().count() != itens.size())) {
                throw invalida("O combo precisa de preço e de pelo menos duas unidades, sem item repetido.");
            }
            if (levePague && (itens.size() != 1 || r.pagueQuantidade() == null || r.pagueQuantidade() < 1
                    || r.pagueQuantidade() >= itens.get(0).quantidade())) {
                throw invalida("No leve X pague Y, escolha um item, com Y menor que X.");
            }
            for (ItemCombo i : itens) {
                if (varianteRepository.findById(i.varianteId())
                        .filter(v -> v.getProdutoLoja().getLojaId().equals(lojaId)).isEmpty()) {
                    throw NotFoundException.of("Variante", i.varianteId());
                }
            }
        } else {
            if (r.descontoPercentual() == null) {
                throw invalida("Informe o percentual de desconto do horário.");
            }
            if (r.produtoLojaId() != null && produtoRepository.findById(r.produtoLojaId())
                    .filter(p -> p.getLojaId().equals(lojaId)).isEmpty()) {
                throw NotFoundException.of("Produto", r.produtoLojaId());
            }
            if (r.categoriaLojaId() != null && categoriaRepository.findById(r.categoriaLojaId())
                    .filter(c -> c.getLojaId().equals(lojaId)).isEmpty()) {
                throw NotFoundException.of("Categoria", r.categoriaLojaId());
            }
        }
        o.setTipo(r.tipo());
        o.setNome(r.nome().trim());
        o.setDiasSemana(r.diasSemana() == null || r.diasSemana().isEmpty() ? null
                : r.diasSemana().stream().distinct().sorted().map(String::valueOf).collect(Collectors.joining(",")));
        o.setHoraInicio(r.horaInicio());
        o.setHoraFim(r.horaFim());
        o.setDataInicio(r.dataInicio());
        o.setDataFim(r.dataFim());
        o.setPagueQuantidade(levePague ? r.pagueQuantidade() : null);
        o.setDescontoPercentual(combo || levePague ? null : r.descontoPercentual());
        o.setPrecoCombo(combo ? r.precoCombo() : null);
        o.setProdutoLojaId(combo || levePague ? null : r.produtoLojaId());
        o.setCategoriaLojaId(combo || levePague ? null : r.categoriaLojaId());
        o.setItens(new ArrayList<>(itens));
    }

    private static BusinessException invalida(String mensagem) {
        return new BusinessException(LojaVirtualErrorCode.OFERTA_INVALIDA, mensagem);
    }

    private static Response resposta(OfertaLoja o) {
        return new Response(o.getId(), o.getLojaId(), o.getTipo(), o.getNome(), o.getSituacao(), o.dias(), o.getHoraInicio(),
                o.getHoraFim(), o.getDataInicio(), o.getDataFim(), o.getDescontoPercentual(), o.getPrecoCombo(),
                o.getProdutoLojaId(), o.getCategoriaLojaId(), o.getItens(),
                o.getPagueQuantidade());
    }
}
