package br.com.cactusdigital.erp.estoque.config;

import br.com.cactusdigital.erp.common.report.PermissaoCusto;
import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.estoque.dto.CurvaAbcItemResponse;
import br.com.cactusdigital.erp.estoque.dto.IndicadoresEstoqueBaseResponse;
import br.com.cactusdigital.erp.estoque.dto.CustoMedioResponse;
import br.com.cactusdigital.erp.estoque.dto.EstoqueMovimentoResponse;
import br.com.cactusdigital.erp.estoque.dto.SaldoEstoqueResponse;
import br.com.cactusdigital.erp.estoque.dto.TransferenciaDadosFiscaisResponse;
import br.com.cactusdigital.erp.estoque.dto.TransferenciaEstoqueResponse;
import java.util.List;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/** Sem CUSTO_CONSULTAR, custo e valor movimentado saem nulos na API e nos relatórios exportados. */
@RestControllerAdvice(basePackages = "br.com.cactusdigital.erp.estoque.controller")
public class OcultacaoCustoAdvice implements ResponseBodyAdvice<Object> {

    @Override
    public boolean supports(MethodParameter retorno, Class<? extends HttpMessageConverter<?>> conversor) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object corpo, MethodParameter retorno, MediaType tipo,
            Class<? extends HttpMessageConverter<?>> conversor, ServerHttpRequest requisicao, ServerHttpResponse resposta) {
        return podeVer() ? corpo : ocultar(corpo);
    }

    /** Para as exportações (PDF/Excel), que não passam pelo advice. */
    @SuppressWarnings("unchecked")
    public static <T> List<T> filtrar(List<T> dados) {
        return podeVer() ? dados : (List<T>) ocultar(dados);
    }

    private static boolean podeVer() {
        return PermissaoCusto.podeVer(SecurityContextHolder.getContext().getAuthentication());
    }

    private static Object ocultar(Object corpo) {
        return switch (corpo) {
            case null -> null;
            case PageResponse<?> p -> new PageResponse<>(p.conteudo().stream().map(OcultacaoCustoAdvice::ocultar).toList(),
                    p.paginaAtual(), p.tamanhoPagina(), p.totalRegistros(), p.totalPaginas(), p.primeiraPagina(),
                    p.ultimaPagina());
            case List<?> l -> l.stream().map(OcultacaoCustoAdvice::ocultar).toList();
            case SaldoEstoqueResponse s -> new SaldoEstoqueResponse(s.id(), s.produtoId(), s.depositoId(), s.depositoNome(),
                    s.quantidade(), s.quantidadeReservada(), s.quantidadeBloqueada(), s.quantidadeDisponivel(), null,
                    s.dataUltimaMovimentacao());
            case CustoMedioResponse c -> new CustoMedioResponse(c.produtoId(), null);
            case EstoqueMovimentoResponse m -> new EstoqueMovimentoResponse(m.id(), m.produtoId(), m.depositoId(), m.loteId(),
                    m.numeroSerieId(), m.tipoMovimento(), m.direcaoAjuste(), m.quantidade(), m.quantidadeAnterior(),
                    m.quantidadeNova(), null, m.origemTipo(), m.origemId(), m.usuarioId(), m.aprovadorId(), m.observacao(),
                    m.dataMovimento());
            case TransferenciaEstoqueResponse t -> new TransferenciaEstoqueResponse(t.id(), t.produtoId(),
                    t.depositoOrigemId(), t.depositoOrigemNome(), t.depositoDestinoId(), t.depositoDestinoNome(), t.loteId(),
                    t.quantidade(), null, t.situacao(), t.usuarioEnvioId(), t.dataEnvio(), t.usuarioRecebimentoId(),
                    t.dataRecebimento(), t.observacao(), t.usuarioAprovacaoId(), t.dataAprovacao(), t.usuarioSeparacaoId(),
                    t.dataSeparacao(), t.quantidadeRecebida(), t.motivoDivergencia(), t.loteCodigo(), t.documentoId());
            case TransferenciaDadosFiscaisResponse f -> new TransferenciaDadosFiscaisResponse(f.transferenciaId(),
                    f.exigeNfe(), f.empresaOrigemId(), f.empresaDestinoId(), f.cfopMesmaUf(), f.cfopOutraUf(),
                    f.produtoId(), f.loteId(), f.quantidade(), null, null, f.situacao(), f.dataEnvio());
            case br.com.cactusdigital.erp.estoque.dto.TransformacaoResponse t ->
                    new br.com.cactusdigital.erp.estoque.dto.TransformacaoResponse(t.id(), t.depositoId(), t.produtoId(),
                            t.quantidade(), null, t.observacao(), t.data(), t.itens().stream()
                                    .map(i -> new br.com.cactusdigital.erp.estoque.dto.TransformacaoResponse.Item(
                                            i.produtoId(), i.quantidade(), null)).toList());
            case br.com.cactusdigital.erp.estoque.dto.RequisicaoConsumoResponse r ->
                    new br.com.cactusdigital.erp.estoque.dto.RequisicaoConsumoResponse(r.id(), r.depositoId(),
                            r.centroCustoId(), r.centroCustoNome(), r.situacao(), r.observacao(), null, r.dataCriacao(),
                            r.criadoPor(), r.dataAtendimento(), r.itens().stream()
                                    .map(i -> new br.com.cactusdigital.erp.estoque.dto.RequisicaoConsumoResponse.Item(
                                            i.produtoId(), i.quantidade(), null)).toList());
            case br.com.cactusdigital.erp.estoque.dto.ConsumoCentroCustoResponse c ->
                    new br.com.cactusdigital.erp.estoque.dto.ConsumoCentroCustoResponse(c.centroCustoId(),
                            c.centroCustoNome(), c.requisicoes(), null);
            case IndicadoresEstoqueBaseResponse b -> b.semCustos();
            case CurvaAbcItemResponse a -> new CurvaAbcItemResponse(a.produtoId(), null, a.percentualParticipacao(),
                    a.percentualAcumulado(), a.classificacao());
            default -> corpo;
        };
    }
}
