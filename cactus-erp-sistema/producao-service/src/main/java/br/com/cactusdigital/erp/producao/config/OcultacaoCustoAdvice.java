package br.com.cactusdigital.erp.producao.config;

import br.com.cactusdigital.erp.common.report.PermissaoCusto;
import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.producao.dto.ApontamentoResponse;
import br.com.cactusdigital.erp.producao.dto.CentroTrabalhoDto;
import br.com.cactusdigital.erp.producao.dto.CustoHistoricoResponse;
import br.com.cactusdigital.erp.producao.dto.CustoNo;
import br.com.cactusdigital.erp.producao.dto.CustoResponse;
import br.com.cactusdigital.erp.producao.dto.OperacaoCusto;
import br.com.cactusdigital.erp.producao.dto.OrdemResponse;
import br.com.cactusdigital.erp.producao.dto.PerfilPrecoResponse;
import br.com.cactusdigital.erp.producao.dto.PrecoResponse;
import br.com.cactusdigital.erp.producao.dto.ProducaoProdutoResponse;
import br.com.cactusdigital.erp.producao.dto.SimulacaoResponse;
import java.util.List;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/** Sem CUSTO_CONSULTAR, custo, margem e lucro saem nulos na API (os serviços continuam calculando com eles). */
@RestControllerAdvice(basePackages = "br.com.cactusdigital.erp.producao.controller")
public class OcultacaoCustoAdvice implements ResponseBodyAdvice<Object> {

    @Override
    public boolean supports(MethodParameter retorno, Class<? extends HttpMessageConverter<?>> conversor) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object corpo, MethodParameter retorno, MediaType tipo,
            Class<? extends HttpMessageConverter<?>> conversor, ServerHttpRequest requisicao, ServerHttpResponse resposta) {
        return PermissaoCusto.podeVer(SecurityContextHolder.getContext().getAuthentication()) ? corpo : ocultar(corpo);
    }

    private static Object ocultar(Object corpo) {
        return switch (corpo) {
            case null -> null;
            case PageResponse<?> p -> new PageResponse<>(p.conteudo().stream().map(OcultacaoCustoAdvice::ocultar).toList(),
                    p.paginaAtual(), p.tamanhoPagina(), p.totalRegistros(), p.totalPaginas(), p.primeiraPagina(),
                    p.ultimaPagina());
            case List<?> l -> l.stream().map(OcultacaoCustoAdvice::ocultar).toList();
            case CustoResponse c -> custo(c);
            case ProducaoProdutoResponse p -> new ProducaoProdutoResponse(p.produtoId(), p.boa(), p.refugo(), null, null, null);
            case SimulacaoResponse s -> new SimulacaoResponse(custo(s.atual()), custo(s.simulado()), null, null);
            case CustoHistoricoResponse h -> new CustoHistoricoResponse(h.id(), h.data(), h.quantidade(), null, null,
                    h.completo(), h.registradoPor());
            case PrecoResponse p -> new PrecoResponse(p.fichaId(), p.produtoId(), p.perfilId(), null, p.completo(),
                    p.semCusto(), null, p.precoAtual(), null, null, null);
            case PerfilPrecoResponse p -> new PerfilPrecoResponse(p.id(), p.empresaId(), p.nome(), p.impostosPercentual(),
                    p.taxasPercentual(), p.despesasPercentual(), null, p.situacao());
            case CentroTrabalhoDto c -> new CentroTrabalhoDto(c.id(), c.empresaId(), c.nome(), c.capacidadeHorasDia(),
                    null, c.situacao(), null, null);
            case ApontamentoResponse a -> apontamento(a);
            case OrdemResponse o -> new OrdemResponse(o.id(), o.empresaId(), o.fichaId(), o.produtoId(),
                    o.depositoInsumoId(), o.depositoAcabadoId(), o.quantidadePlanejada(), o.quantidadeProduzida(),
                    o.quantidadeRefugo(), o.situacao(), o.origem(), o.origemId(), o.dataPrevista(), o.observacao(),
                    o.materiais() == null ? null : o.materiais().stream().map(m -> new OrdemResponse.Material(m.produtoId(),
                            m.quantidadePrevista(), m.quantidadeConsumida(), null, m.empenhado())).toList(),
                    o.apontamentos() == null ? null
                            : o.apontamentos().stream().map(OcultacaoCustoAdvice::apontamento).toList(),
                    null, o.operacoes());
            default -> corpo;
        };
    }

    private static ApontamentoResponse apontamento(ApontamentoResponse a) {
        return new ApontamentoResponse(a.id(), a.quantidadeBoa(), a.quantidadeRefugo(), a.motivoRefugo(), null,
                a.custoCompleto(), a.situacao(), a.mensagem(), a.dataCriacao(), a.criadoPor(),
                a.consumos() == null ? null : a.consumos().stream()
                        .map(c -> new ApontamentoResponse.Consumo(c.produtoId(), c.quantidade(), null, c.lotes())).toList(),
                a.avisoContabil(), null, a.lote(), a.validade(),
                a.coprodutos() == null ? null : a.coprodutos().stream().map(c -> new ApontamentoResponse.Coproduto(
                        c.produtoId(), c.quantidade(), c.percentualCusto(), null)).toList());
    }

    private static CustoResponse custo(CustoResponse c) {
        return new CustoResponse(c.fichaId(), c.produtoId(), c.codigoInterno(), c.nome(), c.unidade(), c.quantidade(),
                null, null, c.completo(), c.semCusto(), nos(c.componentes()), null,
                c.operacoes() == null ? null : c.operacoes().stream()
                        .map(o -> new OperacaoCusto(o.descricao(), o.centro(), o.minutos(), null, null)).toList());
    }

    private static List<CustoNo> nos(List<CustoNo> nos) {
        return nos == null ? null : nos.stream()
                .map(n -> new CustoNo(n.produtoId(), n.codigoInterno(), n.nome(), n.unidade(), n.quantidade(),
                        n.perdaPercentual(), null, null, n.origem(), n.completo(), n.fichaId(), nos(n.componentes())))
                .toList();
    }
}
