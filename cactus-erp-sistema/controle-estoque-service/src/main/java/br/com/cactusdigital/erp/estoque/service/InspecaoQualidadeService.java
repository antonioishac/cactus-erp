package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.estoque.dto.BaixaBloqueioRequest;
import br.com.cactusdigital.erp.estoque.dto.DecisaoInspecaoRequest;
import br.com.cactusdigital.erp.estoque.dto.InspecaoResponse;
import br.com.cactusdigital.erp.estoque.dto.PlanoInspecaoRequest;
import br.com.cactusdigital.erp.estoque.dto.PlanoInspecaoResponse;
import br.com.cactusdigital.erp.estoque.entity.InspecaoQualidade;
import br.com.cactusdigital.erp.estoque.entity.PlanoInspecao;
import br.com.cactusdigital.erp.estoque.entity.SituacaoInspecao;
import br.com.cactusdigital.erp.estoque.exception.EstoqueErrorCode;
import br.com.cactusdigital.erp.estoque.repository.InspecaoQualidadeRepository;
import br.com.cactusdigital.erp.estoque.repository.PlanoInspecaoRepository;
import java.time.Instant;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class InspecaoQualidadeService {

    private final PlanoInspecaoRepository planos;
    private final InspecaoQualidadeRepository inspecoes;
    private final BloqueioEstoqueService bloqueios;
    private final RelatorioEstoqueNomesService nomes;

    @Transactional(readOnly = true)
    public Page<PlanoInspecaoResponse> planos(Long empresaId, Pageable pageable) {
        EscopoEmpresa.exigir(empresaId);
        Page<PlanoInspecao> pagina = planos.findByEmpresaId(empresaId, pageable);
        Map<Long, String> produtos = nomes.nomesProdutos(pagina.stream().map(PlanoInspecao::getProdutoId).toList());
        return pagina.map(p -> resposta(p, produtos.getOrDefault(p.getProdutoId(), "#" + p.getProdutoId())));
    }

    /** Um plano por produto e empresa: grava por cima do existente. */
    @Transactional
    public PlanoInspecaoResponse salvar(PlanoInspecaoRequest request) {
        EscopoEmpresa.exigir(request.empresaId());
        PlanoInspecao plano = planos.findByEmpresaIdAndProdutoId(request.empresaId(), request.produtoId())
                .orElseGet(PlanoInspecao::new);
        plano.setEmpresaId(request.empresaId());
        plano.setProdutoId(request.produtoId());
        plano.setInstrucoes(request.instrucoes().strip());
        plano.setInspecionarProducao(request.inspecionarProducao());
        plano.setInspecionarCompra(request.inspecionarCompra());
        plano.setAtivo(request.ativo());
        return resposta(planos.save(plano), nomes.nomeProduto(plano.getProdutoId()));
    }

    @Transactional(readOnly = true)
    public Page<InspecaoResponse> listar(Long empresaId, SituacaoInspecao situacao, Pageable pageable) {
        EscopoEmpresa.exigir(empresaId);
        Page<InspecaoQualidade> pagina = inspecoes.buscar(empresaId, situacao, pageable);
        Map<Long, String> produtos = nomes.nomesProdutos(pagina.stream().map(InspecaoQualidade::getProdutoId).toList());
        return pagina.map(i -> resposta(i, produtos.getOrDefault(i.getProdutoId(), "#" + i.getProdutoId())));
    }

    @Transactional
    public InspecaoResponse aprovar(Long id, DecisaoInspecaoRequest request, Long usuarioId) {
        InspecaoQualidade inspecao = decidir(id, SituacaoInspecao.APROVADA, request, usuarioId);
        bloqueios.liberar(inspecao.getBloqueioId(), new BaixaBloqueioRequest(null, null));
        return resposta(inspecao, nomes.nomeProduto(inspecao.getProdutoId()));
    }

    /** O saldo reprovado sai como perda, pela mesma regra do descarte de bloqueio. */
    @Transactional
    public InspecaoResponse reprovar(Long id, DecisaoInspecaoRequest request, Long usuarioId) {
        if (request.parecer() == null || request.parecer().isBlank()) {
            throw new BusinessException(EstoqueErrorCode.BLOQUEIO_QUANTIDADE_INVALIDA, "Informe o motivo da reprovação");
        }
        InspecaoQualidade inspecao = decidir(id, SituacaoInspecao.REPROVADA, request, usuarioId);
        bloqueios.descartar(inspecao.getBloqueioId(), new BaixaBloqueioRequest(null, request.aprovadorId()), usuarioId);
        return resposta(inspecao, nomes.nomeProduto(inspecao.getProdutoId()));
    }

    private InspecaoQualidade decidir(Long id, SituacaoInspecao situacao, DecisaoInspecaoRequest request, Long usuarioId) {
        InspecaoQualidade inspecao = inspecoes.travar(id).orElseThrow(() -> NotFoundException.of("Inspeção", id));
        EscopoEmpresa.exigir(inspecao.getEmpresaId());
        if (inspecao.getSituacao() != SituacaoInspecao.PENDENTE) {
            throw new BusinessException(EstoqueErrorCode.BLOQUEIO_QUANTIDADE_INVALIDA, "Inspeção já encerrada");
        }
        inspecao.setSituacao(situacao);
        inspecao.setParecer(request.parecer());
        inspecao.setUsuarioId(usuarioId);
        inspecao.setDataDecisao(Instant.now());
        return inspecao;
    }

    private InspecaoResponse resposta(InspecaoQualidade i, String produtoNome) {
        String instrucoes = planos.findByEmpresaIdAndProdutoId(i.getEmpresaId(), i.getProdutoId())
                .map(PlanoInspecao::getInstrucoes).orElse(null);
        return new InspecaoResponse(i.getId(), i.getProdutoId(), produtoNome, i.getDepositoId(), i.getOrigemTipo(),
                i.getOrigemId(), i.getQuantidade(), i.getSituacao(), instrucoes, i.getParecer(), i.getDataCriacao(),
                i.getDataDecisao());
    }

    private static PlanoInspecaoResponse resposta(PlanoInspecao p, String produtoNome) {
        return new PlanoInspecaoResponse(p.getId(), p.getProdutoId(), produtoNome, p.getInstrucoes(),
                p.isInspecionarProducao(), p.isInspecionarCompra(), p.isAtivo());
    }
}
