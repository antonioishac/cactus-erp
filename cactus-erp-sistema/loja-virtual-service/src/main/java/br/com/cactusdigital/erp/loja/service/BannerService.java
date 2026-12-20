package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.BannerRequest;
import br.com.cactusdigital.erp.loja.dto.BannerResponse;
import br.com.cactusdigital.erp.loja.dto.BannerVitrineResponse;
import br.com.cactusdigital.erp.loja.entity.BannerLoja;
import br.com.cactusdigital.erp.loja.entity.PosicaoBanner;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.BannerLojaRepository;
import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Banners/destaques da home: cadastro pelo lojista e leitura pública (só os vigentes, em ordem). */
@Service
@RequiredArgsConstructor
public class BannerService {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    /** HERO antes de FAIXA (a coluna é texto, então a ordenação do banco seria alfabética), depois a ordem manual. */
    private static final java.util.Comparator<BannerLoja> PELA_POSICAO = java.util.Comparator
            .comparing((BannerLoja b) -> b.getPosicao().ordinal()).thenComparingInt(BannerLoja::getOrdem).thenComparing(BannerLoja::getId);
    static final long TAMANHO_MAXIMO = 3L * 1024 * 1024;

    private final BannerLojaRepository repository;
    private final LojaService lojaService;
    private final VitrineService vitrineService;
    private final ImagemStorageService storage;
    private final EscopoLoja escopo;

    @Transactional(readOnly = true)
    public List<BannerResponse> listar(Long lojaId) {
        lojaService.buscarEntidade(lojaId);
        return repository.findByLojaIdOrderByPosicaoAscOrdemAscIdAsc(lojaId).stream()
                .sorted(PELA_POSICAO).map(this::paraResposta).toList();
    }

    @Transactional
    public BannerResponse criar(BannerRequest request) {
        lojaService.buscarEntidade(request.lojaId());
        validarPeriodo(request);
        PosicaoBanner posicao = request.posicao() != null ? request.posicao() : PosicaoBanner.HERO;
        int proxima = repository.findByLojaIdOrderByPosicaoAscOrdemAscIdAsc(request.lojaId()).stream()
                .filter(b -> b.getPosicao() == posicao).mapToInt(BannerLoja::getOrdem).max().orElse(-1) + 1;
        return paraResposta(repository.save(BannerLoja.builder()
                .lojaId(request.lojaId()).titulo(request.titulo().trim()).subtitulo(request.subtitulo())
                .textoBotao(request.textoBotao()).link(request.link()).posicao(posicao)
                .inicioEm(request.inicioEm()).fimEm(request.fimEm()).ordem(proxima).build()));
    }

    @Transactional
    public BannerResponse atualizar(Long id, BannerRequest request) {
        BannerLoja banner = buscar(id);
        validarPeriodo(request);
        banner.setTitulo(request.titulo().trim());
        banner.setSubtitulo(request.subtitulo());
        banner.setTextoBotao(request.textoBotao());
        banner.setLink(request.link());
        if (request.posicao() != null) {
            banner.setPosicao(request.posicao());
        }
        banner.setInicioEm(request.inicioEm());
        banner.setFimEm(request.fimEm());
        return paraResposta(banner);
    }

    @Transactional
    public BannerResponse alterarSituacao(Long id, Situacao situacao) {
        BannerLoja banner = buscar(id);
        banner.setSituacao(situacao);
        return paraResposta(banner);
    }

    @Transactional
    public void excluir(Long id) {
        BannerLoja banner = buscar(id);
        if (banner.getImagemChave() != null) {
            storage.apagarAoConfirmar(banner.getImagemChave());
        }
        repository.delete(banner);
    }

    /** Reordena os banners de uma posição; a lista deve ter exatamente os ids daquela posição. */
    @Transactional
    public List<BannerResponse> reordenar(Long lojaId, PosicaoBanner posicao, List<Long> ids) {
        lojaService.buscarEntidade(lojaId);
        Map<Long, BannerLoja> doGrupo = repository.findByLojaIdOrderByPosicaoAscOrdemAscIdAsc(lojaId).stream()
                .filter(b -> b.getPosicao() == posicao).collect(Collectors.toMap(BannerLoja::getId, Function.identity()));
        if (ids.size() != doGrupo.size() || new HashSet<>(ids).size() != ids.size() || !doGrupo.keySet().containsAll(ids)) {
            throw new BusinessException(LojaVirtualErrorCode.ORDEM_INVALIDA);
        }
        for (int i = 0; i < ids.size(); i++) {
            doGrupo.get(ids.get(i)).setOrdem(i);
        }
        return listar(lojaId);
    }

    @Transactional
    public BannerResponse definirImagem(Long id, MultipartFile arquivo) {
        BannerLoja banner = buscar(id);
        if (arquivo.getSize() > TAMANHO_MAXIMO) {
            throw new BusinessException(LojaVirtualErrorCode.IMAGEM_GRANDE);
        }
        byte[] bytes;
        try {
            bytes = arquivo.getBytes();
        } catch (IOException e) {
            throw new BusinessException(LojaVirtualErrorCode.IMAGEM_ARMAZENAMENTO);
        }
        FormatoImagem formato = FormatoImagem.detectar(bytes);
        String chave = "banner-" + UUID.randomUUID() + formato.extensao();
        storage.gravar(chave, ProcessadorImagem.processar(bytes, formato.contentType()));
        storage.apagarSeDesfizer(chave);
        if (banner.getImagemChave() != null) {
            storage.apagarAoConfirmar(banner.getImagemChave());
        }
        banner.setImagemChave(chave);
        return paraResposta(banner);
    }

    @Transactional(readOnly = true)
    public ImagemProdutoService.Conteudo imagem(Long id) {
        return conteudoDe(buscar(id));
    }

    // ---- vitrine (público) ----

    @Transactional(readOnly = true)
    public List<BannerVitrineResponse> vigentes(String subdominio) {
        Long lojaId = vitrineService.lojaAtiva(subdominio).getId();
        LocalDate hoje = LocalDate.now(FUSO);
        return repository.findByLojaIdAndSituacaoOrderByPosicaoAscOrdemAscIdAsc(lojaId, Situacao.ATIVO).stream()
                .filter(b -> b.vigenteEm(hoje)).sorted(PELA_POSICAO)
                .map(b -> new BannerVitrineResponse(b.getId(), b.getTitulo(), b.getSubtitulo(), b.getTextoBotao(), b.getLink(),
                        b.getPosicao(), b.getImagemChave() != null, b.getImagemChave()))
                .toList();
    }

    @Transactional(readOnly = true)
    public ImagemProdutoService.Conteudo imagemVigente(String subdominio, Long id) {
        Long lojaId = vitrineService.lojaAtiva(subdominio).getId();
        BannerLoja banner = repository.findById(id)
                .filter(b -> b.getLojaId().equals(lojaId) && b.vigenteEm(LocalDate.now(FUSO)))
                .orElseThrow(() -> NotFoundException.of("Banner", id));
        return conteudoDe(banner);
    }

    // ---- internos ----

    private ImagemProdutoService.Conteudo conteudoDe(BannerLoja banner) {
        if (banner.getImagemChave() == null || !storage.ler(banner.getImagemChave()).exists()) {
            throw NotFoundException.of("Imagem do banner", banner.getId());
        }
        return new ImagemProdutoService.Conteudo(
                storage.ler(banner.getImagemChave()), FormatoImagem.contentTypeDaChave(banner.getImagemChave()));
    }

    private BannerLoja buscar(Long id) {
        BannerLoja banner = repository.findById(id).orElseThrow(() -> NotFoundException.of("Banner", id));
        escopo.exigir(banner.getLojaId());
        return banner;
    }

    private void validarPeriodo(BannerRequest request) {
        if (request.inicioEm() != null && request.fimEm() != null && request.fimEm().isBefore(request.inicioEm())) {
            throw new BusinessException(LojaVirtualErrorCode.BANNER_PERIODO_INVALIDO);
        }
    }

    private BannerResponse paraResposta(BannerLoja b) {
        return new BannerResponse(b.getId(), b.getLojaId(), b.getTitulo(), b.getSubtitulo(), b.getTextoBotao(), b.getLink(),
                b.getPosicao(), b.getImagemChave() != null, b.getOrdem(), b.getInicioEm(), b.getFimEm(), b.getSituacao(),
                b.vigenteEm(LocalDate.now(FUSO)));
    }
}
