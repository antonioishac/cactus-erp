package br.com.cactusdigital.erp.producao.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.producao.client.CustoEstoque;
import br.com.cactusdigital.erp.producao.client.ProdutoCatalogo;
import br.com.cactusdigital.erp.producao.client.ProdutoInfo;
import br.com.cactusdigital.erp.producao.dto.CustoNo;
import br.com.cactusdigital.erp.producao.dto.CustoResponse;
import br.com.cactusdigital.erp.producao.dto.OperacaoCusto;
import br.com.cactusdigital.erp.producao.dto.OrigemCusto;
import br.com.cactusdigital.erp.producao.dto.SimulacaoRequest;
import br.com.cactusdigital.erp.producao.dto.SimulacaoResponse;
import br.com.cactusdigital.erp.producao.entity.FichaTecnica;
import br.com.cactusdigital.erp.producao.entity.FichaTecnicaItem;
import br.com.cactusdigital.erp.producao.exception.ProducaoErrorCode;
import br.com.cactusdigital.erp.producao.repository.FichaTecnicaRepository;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Explode a ficha (multinível) e valoriza as folhas pelo custo médio do estoque, com o cadastro como reserva. */
@Service
@RequiredArgsConstructor
public class CustoService {

    private static final MathContext MC = MathContext.DECIMAL64;
    private static final int ESCALA = 6;

    private final FichaTecnicaService fichaService;
    private final FichaTecnicaRepository repository;
    private final ProdutoCatalogo catalogo;
    private final CustoEstoque custoEstoque;
    private final org.springframework.transaction.support.TransactionTemplate transacao;

    /** Dados lidos uma única vez por cálculo (atual e simulado usam a mesma base). */
    private record Base(Map<Long, FichaTecnica> subfichas, Map<Long, ProdutoInfo> produtos, Map<Long, BigDecimal> medios) {
    }

    private record Valor(BigDecimal total, boolean completo) {
    }

    public CustoResponse calcular(Long fichaId, BigDecimal quantidade) {
        Estrutura estrutura = transacao.execute(status -> estrutura(fichaId));
        return calcular(estrutura.ficha(), quantidade, carregar(estrutura), Map.of());
    }

    public SimulacaoResponse simular(Long fichaId, SimulacaoRequest request) {
        Estrutura estrutura = transacao.execute(status -> estrutura(fichaId));
        FichaTecnica ficha = estrutura.ficha();
        Base base = carregar(estrutura);
        Map<Long, BigDecimal> multiplicadores = request.ajustes().stream()
                .collect(Collectors.toMap(SimulacaoRequest.Ajuste::produtoId,
                        a -> BigDecimal.ONE.add(a.percentual().movePointLeft(2)), BigDecimal::multiply));
        CustoResponse atual = calcular(ficha, request.quantidade(), base, Map.of());
        CustoResponse simulado = calcular(ficha, request.quantidade(), base, multiplicadores);
        BigDecimal variacao = simulado.custoUnitario().subtract(atual.custoUnitario());
        BigDecimal percentual = atual.custoUnitario().signum() == 0 ? null
                : variacao.movePointRight(2).divide(atual.custoUnitario(), 2, RoundingMode.HALF_UP);
        return new SimulacaoResponse(atual, simulado, variacao, percentual);
    }

    private CustoResponse calcular(FichaTecnica ficha, BigDecimal pedida, Base base, Map<Long, BigDecimal> multiplicadores) {
        BigDecimal quantidade = pedida != null ? pedida : ficha.getRendimento();
        Set<String> semCusto = new LinkedHashSet<>();
        Set<Long> caminho = new HashSet<>();
        caminho.add(ficha.getProdutoId());
        List<CustoNo> nos = new ArrayList<>();
        Valor materiais = explodir(ficha, quantidade, base, multiplicadores, caminho, semCusto, nos);
        List<OperacaoCusto> operacoes = operacoes(ficha, quantidade);
        Valor valor = new Valor(materiais.total().add(soma(operacoes)), materiais.completo());
        ProdutoInfo produto = base.produtos().get(ficha.getProdutoId());
        return new CustoResponse(ficha.getId(), produto.id(), produto.codigoInterno(), produto.nome(), ficha.getUnidade(),
                arredondar(quantidade), arredondar(valor.total()), arredondar(valor.total().divide(quantidade, MC)),
                valor.completo(), List.copyOf(semCusto), nos, arredondar(soma(operacoes)), operacoes);
    }

    private Valor explodir(FichaTecnica ficha, BigDecimal quantidade, Base base, Map<Long, BigDecimal> multiplicadores,
            Set<Long> caminho, Set<String> semCusto, List<CustoNo> destino) {
        BigDecimal execucoes = quantidade.divide(ficha.getRendimento(), MC);
        BigDecimal total = BigDecimal.ZERO;
        boolean completo = true;
        for (FichaTecnicaItem item : ficha.getItens()) {
            CustoNo no = no(item, item.consumoBruto().multiply(execucoes, MC), base, multiplicadores, caminho, semCusto);
            destino.add(no);
            total = total.add(no.custoTotal() != null ? no.custoTotal() : BigDecimal.ZERO);
            completo &= no.completo();
        }
        return new Valor(total, completo);
    }

    private CustoNo no(FichaTecnicaItem item, BigDecimal quantidade, Base base, Map<Long, BigDecimal> multiplicadores,
            Set<Long> caminho, Set<String> semCusto) {
        Long produtoId = item.getProdutoId();
        ProdutoInfo produto = base.produtos().get(produtoId);
        BigDecimal multiplicador = multiplicadores.getOrDefault(produtoId, BigDecimal.ONE);
        FichaTecnica subficha = base.subfichas().get(produtoId);
        List<CustoNo> componentes = new ArrayList<>();
        BigDecimal unitario;
        BigDecimal total;
        OrigemCusto origem;
        boolean completo = true;
        Long fichaId = null;
        if (subficha != null) {
            if (!caminho.add(produtoId)) {
                throw new BusinessException(ProducaoErrorCode.FICHA_CICLO);
            }
            Valor valor = explodir(subficha, quantidade, base, multiplicadores, caminho, semCusto, componentes);
            caminho.remove(produtoId);
            total = valor.total().add(soma(operacoes(subficha, quantidade))).multiply(multiplicador, MC);
            unitario = quantidade.signum() == 0 ? BigDecimal.ZERO : total.divide(quantidade, MC);
            origem = OrigemCusto.FICHA;
            completo = valor.completo();
            fichaId = subficha.getId();
        } else {
            BigDecimal custo = base.medios().get(produtoId);
            origem = OrigemCusto.ESTOQUE_MEDIO;
            if (!positivo(custo)) {
                custo = produto.valorCusto();
                origem = OrigemCusto.CADASTRO_CUSTO;
            }
            if (!positivo(custo)) {
                custo = produto.valorCompra();
                origem = OrigemCusto.CADASTRO_COMPRA;
            }
            if (positivo(custo)) {
                unitario = custo.multiply(multiplicador, MC);
                total = unitario.multiply(quantidade, MC);
            } else {
                unitario = null;
                total = null;
                origem = OrigemCusto.SEM_CUSTO;
                completo = false;
                semCusto.add(produto.codigoInterno() + " - " + produto.nome());
            }
        }
        return new CustoNo(produtoId, produto.codigoInterno(), produto.nome(), produto.produtoUnidadeSigla(),
                arredondar(quantidade), item.getPerdaPercentual(), arredondar(unitario), arredondar(total), origem, completo,
                fichaId, componentes);
    }

    private static List<OperacaoCusto> operacoes(FichaTecnica ficha, BigDecimal quantidade) {
        BigDecimal execucoes = quantidade.divide(ficha.getRendimento(), MC);
        return ficha.getOperacoes().stream().map(o -> {
            BigDecimal minutos = o.minutos(execucoes);
            BigDecimal custoHora = o.getCentro().getCustoHora();
            return new OperacaoCusto(o.getDescricao(), o.getCentro().getNome(), arredondar(minutos), custoHora,
                    CustoHora.custo(minutos, custoHora));
        }).toList();
    }

    private static BigDecimal soma(List<OperacaoCusto> operacoes) {
        return operacoes.stream().map(OperacaoCusto::custoTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private record Estrutura(FichaTecnica ficha, Map<Long, FichaTecnica> subfichas, Set<Long> produtos) {
    }

    /** Carrega as subfichas vigentes nível a nível (vale a maior versão), já com tudo o que o cálculo vai ler. */
    private Estrutura estrutura(Long fichaId) {
        FichaTecnica raiz = fichaService.entidade(fichaId);
        inicializar(raiz);
        LocalDate hoje = LocalDate.now();
        Map<Long, FichaTecnica> subfichas = new HashMap<>();
        Set<Long> vistos = new HashSet<>();
        vistos.add(raiz.getProdutoId());
        Set<Long> nivel = insumos(raiz);
        while (!nivel.isEmpty()) {
            vistos.addAll(nivel);
            Set<Long> proximo = new HashSet<>();
            repository.findByEmpresaIdAndProdutoIdInAndSituacao(raiz.getEmpresaId(), nivel, Situacao.ATIVO).stream()
                    .filter(f -> f.vigenteEm(hoje))
                    .sorted(Comparator.comparingInt(FichaTecnica::getVersao))
                    .forEach(f -> subfichas.put(f.getProdutoId(), f));
            nivel.stream().map(subfichas::get).filter(f -> f != null).forEach(f -> proximo.addAll(insumos(f)));
            proximo.removeAll(vistos);
            nivel = proximo;
        }
        subfichas.values().forEach(CustoService::inicializar);
        return new Estrutura(raiz, subfichas, vistos);
    }

    private static void inicializar(FichaTecnica ficha) {
        ficha.getItens().size();
        ficha.getOperacoes().forEach(o -> o.getCentro().getNome());
    }

    private Base carregar(Estrutura estrutura) {
        FichaTecnica raiz = estrutura.ficha();
        Map<Long, ProdutoInfo> produtos = new HashMap<>();
        estrutura.produtos().forEach(id -> produtos.put(id, catalogo.buscar(id)));
        List<Long> folhas = estrutura.produtos().stream()
                .filter(id -> !id.equals(raiz.getProdutoId()) && !estrutura.subfichas().containsKey(id))
                .toList();
        Map<Long, BigDecimal> medios = folhas.isEmpty() ? Map.of() : custoEstoque.custosMedios(raiz.getEmpresaId(), folhas);
        return new Base(estrutura.subfichas(), produtos, medios);
    }

    private static Set<Long> insumos(FichaTecnica ficha) {
        return ficha.getItens().stream().map(FichaTecnicaItem::getProdutoId).collect(Collectors.toSet());
    }

    private static boolean positivo(BigDecimal valor) {
        return valor != null && valor.signum() > 0;
    }

    private static BigDecimal arredondar(BigDecimal valor) {
        return valor == null ? null : valor.setScale(ESCALA, RoundingMode.HALF_UP);
    }
}
