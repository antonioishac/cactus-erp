package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.GrupoOpcaoDto;
import br.com.cactusdigital.erp.loja.entity.GrupoOpcao;
import br.com.cactusdigital.erp.loja.entity.OpcaoEscolhida;
import br.com.cactusdigital.erp.loja.entity.OpcaoProduto;
import br.com.cactusdigital.erp.loja.entity.RegraPrecoOpcao;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.GrupoOpcaoRepository;
import br.com.cactusdigital.erp.loja.repository.ProdutoLojaRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Complementos do produto. O preço cobrado sai sempre daqui, nunca do cliente. */
@Service
@RequiredArgsConstructor
public class OpcaoProdutoService {

    private final GrupoOpcaoRepository repository;
    private final ProdutoLojaRepository produtoRepository;
    private final EscopoLoja escopo;

    public record Selecao(List<OpcaoEscolhida> opcoes, BigDecimal acrescimo) {
    }

    @Transactional(readOnly = true)
    public List<GrupoOpcaoDto> listar(Long produtoId) {
        exigirProduto(produtoId);
        return repository.findByProdutoLojaIdOrderByOrdemAscIdAsc(produtoId).stream().map(g -> dto(g, false)).toList();
    }

    /** Só opções ativas, para a vitrine (o chamador já validou a loja do produto). */
    @Transactional(readOnly = true)
    public List<GrupoOpcaoDto> publicas(Long produtoId) {
        return repository.findByProdutoLojaIdOrderByOrdemAscIdAsc(produtoId).stream()
                .map(g -> dto(g, true))
                .filter(g -> !g.opcoes().isEmpty())
                .toList();
    }

    /** Substitui os grupos do produto, preservando os ids informados. */
    @Transactional
    public List<GrupoOpcaoDto> salvar(Long produtoId, List<GrupoOpcaoDto> pedidos) {
        exigirProduto(produtoId);
        List<GrupoOpcao> atuais = repository.findByProdutoLojaIdOrderByOrdemAscIdAsc(produtoId);
        List<GrupoOpcao> mantidos = new ArrayList<>();
        for (int i = 0; i < pedidos.size(); i++) {
            GrupoOpcaoDto pedido = pedidos.get(i);
            long ativas = pedido.opcoes().stream().filter(GrupoOpcaoDto.Opcao::ativa).count();
            if (pedido.minEscolhas() > pedido.maxEscolhas() || pedido.minEscolhas() > ativas) {
                throw new BusinessException(LojaVirtualErrorCode.GRUPO_OPCAO_INVALIDO);
            }
            GrupoOpcao grupo = pedido.id() == null ? GrupoOpcao.builder().produtoLojaId(produtoId).build()
                    : atuais.stream().filter(g -> g.getId().equals(pedido.id())).findFirst()
                            .orElseThrow(() -> NotFoundException.of("Grupo de opções", pedido.id()));
            grupo.setNome(pedido.nome().trim());
            grupo.setMinEscolhas(pedido.minEscolhas());
            grupo.setMaxEscolhas(pedido.maxEscolhas());
            grupo.setRegraPreco(pedido.regraPreco());
            grupo.setOrdem(i);
            List<OpcaoProduto> opcoes = new ArrayList<>();
            for (int n = 0; n < pedido.opcoes().size(); n++) {
                GrupoOpcaoDto.Opcao o = pedido.opcoes().get(n);
                OpcaoProduto opcao = o.id() == null ? OpcaoProduto.builder().grupo(grupo).build()
                        : grupo.getOpcoes().stream().filter(x -> x.getId().equals(o.id())).findFirst()
                                .orElseThrow(() -> NotFoundException.of("Opção", o.id()));
                opcao.setNome(o.nome().trim());
                opcao.setPreco(o.preco());
                opcao.setAtiva(o.ativa());
                opcao.setOrdem(n);
                opcoes.add(opcao);
            }
            grupo.getOpcoes().clear();
            grupo.getOpcoes().addAll(opcoes);
            mantidos.add(repository.save(grupo));
        }
        repository.deleteAll(atuais.stream().filter(g -> !mantidos.contains(g)).toList());
        repository.flush();
        return mantidos.stream().map(g -> dto(g, false)).toList();
    }

    /** Valida mínimo/máximo por grupo e calcula o acréscimo ao preço unitário. */
    @Transactional(readOnly = true)
    public Selecao resolver(Long produtoId, List<Long> ids) {
        List<Long> pedidas = ids == null ? List.of() : ids;
        if (new HashSet<>(pedidas).size() != pedidas.size()) {
            throw new BusinessException(LojaVirtualErrorCode.OPCAO_INVALIDA);
        }
        List<OpcaoEscolhida> escolhidas = new ArrayList<>();
        BigDecimal acrescimo = BigDecimal.ZERO;
        for (GrupoOpcao grupo : repository.findByProdutoLojaIdOrderByOrdemAscIdAsc(produtoId)) {
            List<OpcaoProduto> ativas = grupo.getOpcoes().stream().filter(OpcaoProduto::isAtiva).toList();
            if (ativas.isEmpty()) {
                continue;
            }
            List<OpcaoProduto> doGrupo = ativas.stream().filter(o -> pedidas.contains(o.getId())).toList();
            if (doGrupo.size() < grupo.getMinEscolhas() || doGrupo.size() > grupo.getMaxEscolhas()) {
                throw new BusinessException(LojaVirtualErrorCode.OPCAO_QUANTIDADE);
            }
            var precos = doGrupo.stream().map(OpcaoProduto::getPreco);
            acrescimo = acrescimo.add(grupo.getRegraPreco() == RegraPrecoOpcao.MAIOR
                    ? precos.max(BigDecimal::compareTo).orElse(BigDecimal.ZERO)
                    : precos.reduce(BigDecimal.ZERO, BigDecimal::add));
            doGrupo.forEach(o -> escolhidas.add(new OpcaoEscolhida(o.getId(), grupo.getNome(), o.getNome(), o.getPreco())));
        }
        if (escolhidas.size() != pedidas.size()) {
            throw new BusinessException(LojaVirtualErrorCode.OPCAO_INVALIDA);
        }
        return new Selecao(escolhidas, acrescimo);
    }

    private void exigirProduto(Long produtoId) {
        escopo.exigir(produtoRepository.findById(produtoId)
                .orElseThrow(() -> NotFoundException.of("Produto", produtoId)).getLojaId());
    }

    private static GrupoOpcaoDto dto(GrupoOpcao g, boolean soAtivas) {
        return new GrupoOpcaoDto(g.getId(), g.getNome(), g.getMinEscolhas(), g.getMaxEscolhas(), g.getRegraPreco(),
                g.getOpcoes().stream().filter(o -> !soAtivas || o.isAtiva())
                        .map(o -> new GrupoOpcaoDto.Opcao(o.getId(), o.getNome(), o.getPreco(), o.isAtiva())).toList());
    }
}
