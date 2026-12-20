package br.com.cactusdigital.erp.agentes.imagem;

import br.com.cactusdigital.erp.agentes.agente.Agente;
import br.com.cactusdigital.erp.agentes.agente.ContextoAgente;
import br.com.cactusdigital.erp.agentes.agente.NovaProposta;
import br.com.cactusdigital.erp.agentes.agente.ResultadoAgente;
import br.com.cactusdigital.erp.agentes.cliente.CadastroBaseClient;
import br.com.cactusdigital.erp.agentes.cliente.ProdutoCadastro;
import br.com.cactusdigital.erp.agentes.config.AgentesProperties;
import br.com.cactusdigital.erp.agentes.service.PropostasExistentes;
import br.com.cactusdigital.erp.common.rest.PageResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Acha, confere e trata a foto dos produtos que estão sem imagem.
 * <p>
 * Para cada produto: fontes licenciadas por GTIN (e por nome como reserva) → baixa com defesa de SSRF → trata (fundo,
 * recorte, quadrado branco, JPEG leve) → o modelo com visão confere se é o mesmo produto → proposta com a foto tratada
 * como pré-visualização, a fonte e a licença como evidência. Nada é gravado no cadastro aqui.
 */
@Component
public class AgenteImagensProduto implements Agente {

    public static final String CODIGO = "IMAGENS_PRODUTO";
    public static final String TIPO_PROPOSTA = "IMAGEM_PRODUTO";

    private static final Logger log = LoggerFactory.getLogger(AgenteImagensProduto.class);
    private static final int TAMANHO_PAGINA = 50;
    private static final int MAX_PAGINAS = 20;
    private static final int MAX_CANDIDATAS = 3;
    /** Achou por nome (sem GTIN que confirme): nunca chega perto da confiança de uma foto por GTIN. */
    private static final BigDecimal FATOR_POR_NOME = new BigDecimal("0.85");
    private static final BigDecimal SATISFATORIA = new BigDecimal("0.90");
    private static final BigDecimal MINIMA_PARA_PROPOR = new BigDecimal("0.50");

    private final CadastroBaseClient cadastro;
    private final List<FonteImagem> fontes;
    private final BaixadorImagem baixador;
    private final TratadorImagem tratador;
    private final AvaliadorImagem avaliador;
    private final PropostasExistentes propostas;
    private final AgentesProperties propriedades;
    private final JsonMapper json = JsonMapper.builder().build();

    public AgenteImagensProduto(CadastroBaseClient cadastro, List<FonteImagem> fontes, BaixadorImagem baixador,
            TratadorImagem tratador, AvaliadorImagem avaliador, PropostasExistentes propostas, AgentesProperties propriedades) {
        this.cadastro = cadastro;
        this.fontes = fontes;
        this.baixador = baixador;
        this.tratador = tratador;
        this.avaliador = avaliador;
        this.propostas = propostas;
        this.propriedades = propriedades;
    }

    @Override
    public String codigo() {
        return CODIGO;
    }

    @Override
    public String nome() {
        return "Imagens de produto";
    }

    @Override
    public String descricao() {
        return "Encontra e trata a foto dos produtos sem imagem (fontes com licença conhecida), confere com visão se é o produto certo e propõe para aprovação. A foto aprovada vai para o PDV e a loja pela sincronização normal.";
    }

    @Override
    public ResultadoAgente executar(ContextoAgente contexto) {
        int lote = propriedades.imagens().lote();
        List<NovaProposta> novas = new ArrayList<>();
        int analisados = 0;
        int semFoto = 0;
        int baixaConfianca = 0;
        for (int pagina = 0; pagina < MAX_PAGINAS && analisados < lote; pagina++) {
            PageResponse<ProdutoCadastro> fila = cadastro.produtosSemImagem(pagina, TAMANHO_PAGINA);
            if (fila == null || fila.conteudo() == null || fila.conteudo().isEmpty()) {
                break;
            }
            for (ProdutoCadastro produto : fila.conteudo()) {
                if (analisados >= lote) {
                    break;
                }
                if (propostas.jaPropos(contexto.empresaId(), TIPO_PROPOSTA, produto.id())) {
                    continue;
                }
                analisados++;
                Optional<NovaProposta> proposta = tentar(contexto, produto);
                if (proposta.isPresent()) {
                    novas.add(proposta.get());
                } else {
                    semFoto++;
                }
            }
            if (pagina + 1 >= fila.totalPaginas()) {
                break;
            }
        }
        String resumo = analisados + " produto(s) sem foto analisado(s): " + novas.size() + " proposta(s), "
                + semFoto + " sem foto confiável encontrada.";
        log.info("Agente de imagens (empresa {}): {}", contexto.empresaId(), resumo);
        return new ResultadoAgente(novas, analisados, resumo);
    }

    private Optional<NovaProposta> tentar(ContextoAgente contexto, ProdutoCadastro produto) {
        List<CandidataImagem> candidatas = new ArrayList<>();
        for (FonteImagem fonte : fontes) {
            candidatas.addAll(fonte.buscar(produto));
            if (candidatas.stream().anyMatch(CandidataImagem::porGtin)) {
                break; // GTIN confirmou: não precisa de busca por nome
            }
        }
        // por GTIN primeiro
        candidatas.sort((a, b) -> Boolean.compare(b.porGtin(), a.porGtin()));
        NovaProposta melhor = null;
        for (CandidataImagem candidata : candidatas.stream().limit(MAX_CANDIDATAS).toList()) {
            Optional<NovaProposta> avaliada = avaliar(contexto, produto, candidata);
            if (avaliada.isPresent() && (melhor == null || avaliada.get().confianca().compareTo(melhor.confianca()) > 0)) {
                melhor = avaliada.get();
            }
            if (melhor != null && melhor.confianca().compareTo(SATISFATORIA) >= 0) {
                break;
            }
        }
        return Optional.ofNullable(melhor);
    }

    private Optional<NovaProposta> avaliar(ContextoAgente contexto, ProdutoCadastro produto, CandidataImagem candidata) {
        Optional<byte[]> bruta = baixador.baixar(candidata.urlImagem());
        if (bruta.isEmpty()) {
            return Optional.empty();
        }
        Optional<TratadorImagem.Tratada> tratada = tratador.tratar(bruta.get(), propriedades.imagens().tamanhoSaida());
        if (tratada.isEmpty()) {
            return Optional.empty(); // ilegível ou pequena demais
        }
        AvaliadorImagem.Avaliacao avaliacao;
        try {
            avaliacao = avaliador.avaliar(contexto.modelo(), produto, candidata, tratada.get().jpeg());
        } catch (RuntimeException e) {
            log.info("Visão indisponível para o produto {}: {}", produto.id(), e.getMessage());
            return Optional.empty(); // sem visão não dá para garantir que é o produto: não propõe
        }
        BigDecimal confianca = avaliacao.confianca();
        log.info("Produto {} ({}): foto {} avaliada: corresponde={}, confiança={}, problemas={}, motivo={}", produto.id(), produto.nome(),
                candidata.urlImagem(), avaliacao.corresponde(), confianca, avaliacao.problemas(), avaliacao.motivo());
        if (!candidata.porGtin()) {
            confianca = confianca.multiply(FATOR_POR_NOME).setScale(3, RoundingMode.HALF_UP);
        }
        if (!avaliacao.corresponde() || confianca.compareTo(MINIMA_PARA_PROPOR) < 0) {
            return Optional.empty();
        }
        String nome = produto.descricaoPdv() != null && !produto.descricaoPdv().isBlank() ? produto.descricaoPdv() : produto.nome();
        return Optional.of(new NovaProposta(TIPO_PROPOSTA, "PRODUTO", produto.id(), "Foto para " + nome,
                "Foto de " + candidata.fonte() + (candidata.porGtin() ? " (conferida por GTIN)" : " (encontrada por nome)")
                        + ". Tratada para " + propriedades.imagens().tamanhoSaida() + "×" + propriedades.imagens().tamanhoSaida() + ", fundo branco.",
                payload(produto, candidata, tratada.get()), evidencia(candidata, avaliacao, tratada.get(), confianca),
                confianca, new NovaProposta.Anexo("image/jpeg", tratada.get().jpeg())));
    }

    private String payload(ProdutoCadastro produto, CandidataImagem candidata, TratadorImagem.Tratada tratada) {
        Map<String, Object> mapa = new LinkedHashMap<>();
        mapa.put("produtoId", produto.id());
        mapa.put("hash", tratada.sha256());
        mapa.put("fonte", candidata.fonte());
        mapa.put("licenca", candidata.licenca());
        return json.writeValueAsString(mapa);
    }

    private String evidencia(CandidataImagem candidata, AvaliadorImagem.Avaliacao avaliacao, TratadorImagem.Tratada tratada,
            BigDecimal confianca) {
        Map<String, Object> mapa = new LinkedHashMap<>();
        mapa.put("fonte", candidata.fonte());
        mapa.put("licenca", candidata.licenca());
        mapa.put("paginaOrigem", candidata.paginaOrigem());
        mapa.put("encontradaPor", candidata.porGtin() ? "GTIN" : "NOME");
        mapa.put("nomeNaFonte", candidata.nomeNaFonte());
        mapa.put("marcaNaFonte", candidata.marcaNaFonte());
        mapa.put("avaliadaPeloModelo", avaliacao.avaliadaPeloModelo());
        mapa.put("corresponde", avaliacao.corresponde());
        mapa.put("problemas", avaliacao.problemas());
        mapa.put("motivoDoModelo", avaliacao.motivo());
        mapa.put("tamanhoOriginal", tratada.larguraOriginal() + "x" + tratada.alturaOriginal());
        mapa.put("fundoLimpo", tratada.fundoLimpo());
        mapa.put("confiancaFinal", confianca);
        return json.writeValueAsString(mapa);
    }
}
