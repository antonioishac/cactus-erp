package br.com.cactuserp.pdv.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Grava no banco local um cadastro vindo do ERP, casando pelo {@code ID_ERP}
 * (upsert): atualiza se o vínculo já existe, insere se não existe.
 *
 * <p>JDBC direto, não JPA, de propósito: é uma tradução campo a campo de um
 * formato externo para colunas, sem regra de negócio do PDV no meio, e
 * várias colunas obrigatórias do PDV não têm equivalente no ERP (ver
 * "padrões" abaixo). Cada método roda dentro da transação de quem chama
 * ({@link SincronizacaoPullService}, uma por página).
 *
 * <h3>O que o ERP não manda e como é resolvido</h3>
 * <ul>
 *   <li><b>Produto</b>: subgrupo, tipo e grupo tributário são obrigatórios no
 *       PDV e não existem no payload. Produto NOVO recebe os padrões
 *       configurados ({@code cactus.pdv.sync.produto.*-padrao-id});
 *       produto já vinculado mantém os valores locais. A unidade é resolvida
 *       pela sigla (criada se não existir).</li>
 *   <li><b>Operador</b>: o ERP não manda o nome do colaborador; o colaborador
 *       novo nasce com o login como nome. Operador inativo ou bloqueado no
 *       ERP tem a senha local invalidada (prefixo {@code !}, que nunca casa
 *       no BCrypt), porque {@code PDV_OPERADOR} não tem coluna de situação.</li>
 *   <li><b>Cliente / forma de pagamento</b>: o PDV não tem coluna de
 *       situação; inativos no ERP continuam no PDV (venda antiga ainda os
 *       referencia), só não são criados se ainda não existirem.</li>
 * </ul>
 */
@Service
public class ImportadorCadastroErp {

    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger(ImportadorCadastroErp.class);

    /** {@code TipoItemSped} do ERP chega pelo nome; o PDV guarda o código do Registro 0200. */
    private static final Map<String, String> TIPO_ITEM_SPED = Map.ofEntries(
            Map.entry("MERCADORIA_PARA_REVENDA", "00"), Map.entry("MATERIA_PRIMA", "01"), Map.entry("EMBALAGEM", "02"),
            Map.entry("PRODUTO_EM_PROCESSO", "03"), Map.entry("PRODUTO_ACABADO", "04"), Map.entry("SUBPRODUTO", "05"),
            Map.entry("PRODUTO_INTERMEDIARIO", "06"), Map.entry("MATERIAL_USO_CONSUMO", "07"),
            Map.entry("ATIVO_IMOBILIZADO", "08"), Map.entry("SERVICOS", "09"), Map.entry("OUTROS_INSUMOS", "10"),
            Map.entry("OUTRAS", "99"));
    /** {@code TefTipoGp} do ERP → domínio de {@code PDV_TIPO_PAGAMENTO.TEF_TIPO_GP} (1/2/3/N). */
    private static final Map<String, String> TEF_TIPO_GP = Map.of(
            "TEF_DIAL", "1", "TECBAN", "2", "TEF_HIPERLINK", "3", "NENHUM", "N");
    private static final Set<String> UNIDADES_FRACIONAVEIS = Set.of("KG", "LT", "GR", "ML");

    private final JdbcTemplate jdbc;
    private final Long subgrupoPadraoId;
    private final Long tipoPadraoId;
    private final Long grupoTributarioPadraoId;
    private final String envioAPartirDe;

    public ImportadorCadastroErp(JdbcTemplate jdbc,
                                 @Value("${cactus.pdv.sync.envio.a-partir-de:}") String envioAPartirDe,
                                 @Value("${cactus.pdv.sync.produto.subgrupo-padrao-id:}") Long subgrupoPadraoId,
                                 @Value("${cactus.pdv.sync.produto.tipo-padrao-id:}") Long tipoPadraoId,
                                 @Value("${cactus.pdv.sync.produto.grupo-tributario-padrao-id:}") Long grupoTributarioPadraoId) {
        this.jdbc = jdbc;
        this.envioAPartirDe = envioAPartirDe == null || envioAPartirDe.isBlank() ? null : envioAPartirDe;
        this.subgrupoPadraoId = subgrupoPadraoId;
        this.tipoPadraoId = tipoPadraoId;
        this.grupoTributarioPadraoId = grupoTributarioPadraoId;
    }

    // ================================================================ produto

    public void importarProduto(JsonNode p) {
        long idErp = p.path("id").asLong();
        Long idLocal = idLocal("PRODUTO", idErp);
        Long unidadeId = unidadePorSigla(texto(p, "produtoUnidadeSigla"));
        Object[] valores = {
                unidadeId, limitar(texto(p, "gtin"), 14), limitar(texto(p, "codigoInterno"), 50), limitar(texto(p, "nome"), 100),
                limitar(texto(p, "descricao"), 250), limitar(texto(p, "descricaoPdv"), 30),
                decimal(p, "valorCompra"), decimal(p, "valorVenda"), decimal(p, "valorCusto"),
                decimal(p, "estoqueMinimo"), decimal(p, "estoqueMaximo"),
                limitar(texto(p, "ncmCodigo"), 8), limitar(texto(p, "cestCodigo"), 7),
                primeiraLetra(texto(p, "iat")), primeiraLetra(texto(p, "ippt")),
                traduzir(TIPO_ITEM_SPED, texto(p, "tipoItemSped"), null), limitar(texto(p, "totalizadorParcial"), 10),
                p.hasNonNull("codigoBalanca") ? p.get("codigoBalanca").asInt() : null, primeiraLetra(texto(p, "pafPSt")),
                semPrefixo(texto(p, "cstIcmsPadrao"), "CST_"), semPrefixo(texto(p, "csosnPadrao"), "CSOSN_"),
                decimal(p, "aliquotaIcmsPadrao"), decimal(p, "aliquotaIpiPadrao"), decimal(p, "aliquotaPisPadrao"),
                decimal(p, "aliquotaCofinsPadrao"), decimal(p, "aliquotaIssqnPadrao"),
                primeiraLetra(texto(p, "situacao")), simNao(p, "exigeVerificacaoIdade"),
                limitar(texto(p, "cstIbsCbsPadrao"), 3), limitar(texto(p, "classificacaoIbsCbsPadrao"), 6),
                decimal(p, "percentualReducaoIbsPadrao"), decimal(p, "percentualReducaoCbsPadrao")
        };
        String colunas = "ID_PRODUTO_UNIDADE, GTIN, CODIGO_INTERNO, NOME, DESCRICAO, DESCRICAO_PDV, VALOR_COMPRA, VALOR_VENDA, "
                + "VALOR_CUSTO, ESTOQUE_MINIMO, ESTOQUE_MAXIMO, CODIGO_NCM, CODIGO_CEST, IAT, IPPT, TIPO_ITEM_SPED, "
                + "TOTALIZADOR_PARCIAL, CODIGO_BALANCA, PAF_P_ST, CST, CSOSN, TAXA_ICMS, TAXA_IPI, TAXA_PIS, TAXA_COFINS, "
                + "TAXA_ISSQN, SITUACAO, EXIGE_VERIFICACAO_IDADE, CST_IBS_CBS, CLASSIFICACAO_IBS_CBS, "
                + "PERC_REDUCAO_IBS, PERC_REDUCAO_CBS";

        Long subgrupoErp = subgrupoPorNome(texto(p, "produtoGrupoNome"), texto(p, "produtoSubgrupoNome"));
        Long tipoErp = tipoPorDescricao(texto(p, "produtoTipoDescricao"));
        if (idLocal == null) {
            // Produto cadastrado antes à mão/por massa de teste no PDV com o MESMO GTIN: adota (vincula) em vez de duplicar.
            idLocal = adotarPorGtin(limitar(texto(p, "gtin"), 14), idErp);
        }
        if (idLocal != null) {
            jdbc.update("UPDATE PRODUTO SET " + colunas.replace(", ", " = ?, ") + " = ? WHERE ID = ?", concat(valores, idLocal));
            // Classificação do ERP prevalece quando vem; sem ela mantém a local.
            if (subgrupoErp != null) jdbc.update("UPDATE PRODUTO SET ID_PRODUTO_SUBGRUPO = ? WHERE ID = ?", subgrupoErp, idLocal);
            if (tipoErp != null) jdbc.update("UPDATE PRODUTO SET ID_PRODUTO_TIPO = ? WHERE ID = ?", tipoErp, idLocal);
        } else {
            Long subgrupoNovo = subgrupoErp != null ? subgrupoErp : subgrupoPadraoId != null ? subgrupoPadraoId : subgrupoImportado();
            Long tipoNovo = tipoErp != null ? tipoErp : tipoPadraoId != null ? tipoPadraoId
                    : primeiroId("SELECT ID FROM PRODUTO_TIPO ORDER BY ID LIMIT 1");
            Long grupoTribNovo = grupoTributarioPadraoId != null ? grupoTributarioPadraoId
                    : primeiroId("SELECT ID FROM TRIBUT_GRUPO_TRIBUTARIO ORDER BY ID LIMIT 1");
            if (subgrupoNovo == null || tipoNovo == null || grupoTribNovo == null) {
                throw new IllegalStateException("Produto #" + idErp + " do ERP não existe no PDV e faltam tipo de produto/"
                        + "grupo tributário: o banco do PDV não tem nenhum cadastrado e cactus.pdv.sync.produto.*-padrao-id não estão configurados.");
            }
            idLocal = inserir("INSERT INTO PRODUTO (" + colunas + ", ID_PRODUTO_SUBGRUPO, ID_PRODUTO_TIPO, "
                            + "ID_TRIBUT_GRUPO_TRIBUTARIO, QUANTIDADE_ESTOQUE, ID_ERP) VALUES (" + marcadores(valores.length + 5) + ")",
                    concat(valores, subgrupoNovo, tipoNovo, grupoTribNovo,
                            decimal(p, "quantidadeEstoque") != null ? decimal(p, "quantidadeEstoque") : BigDecimal.ZERO, idErp));
        }
        // Saldo: só no produto NOVO (carga inicial, soma dos depósitos da loja no ERP). Depois disso o
        // saldo do PDV muda só pelo próprio ledger (EstoqueMovimentoService), nunca sobrescrito pelo pull.
        substituirFaixasPreco(idLocal, p.path("faixasPreco"));
        substituirImagens(idLocal, p.path("imagens"));
        substituirCodigosBarras(idLocal, p.path("codigosBarras"));
    }

    /** Códigos de embalagem vêm inteiros; um código que mudou de produto no ERP sai do antigo. ERP sem o campo: mantém. */
    private void substituirCodigosBarras(long produtoId, JsonNode codigos) {
        if (!codigos.isArray()) return;
        jdbc.update("DELETE FROM PRODUTO_CODIGO_BARRAS WHERE ID_PRODUTO = ?", produtoId);
        for (JsonNode c : codigos) {
            String codigo = limitar(texto(c, "codigo"), 14);
            if (codigo == null || codigo.isBlank() || decimal(c, "fator") == null) continue;
            jdbc.update("DELETE FROM PRODUTO_CODIGO_BARRAS WHERE CODIGO = ?", codigo);
            jdbc.update("INSERT INTO PRODUTO_CODIGO_BARRAS (ID_PRODUTO, CODIGO, FATOR) VALUES (?,?,?)",
                    produtoId, codigo, decimal(c, "fator"));
        }
    }

    /**
     * Imagens do ERP chegam como URL e ficam em {@code PRODUTO_IMAGEM.CAMINHO} (a coluna aceita URL). Só as linhas que
     * já são URL são trocadas pelas do ERP; imagem colocada à mão no PDV (caminho de arquivo) não é tocada.
     */
    private void substituirImagens(long produtoId, JsonNode imagens) {
        jdbc.update("DELETE FROM PRODUTO_IMAGEM WHERE ID_PRODUTO = ? AND (CAMINHO LIKE 'http://%' OR CAMINHO LIKE 'https://%')", produtoId);
        if (!imagens.isArray()) return;
        for (JsonNode i : imagens) {
            String url = limitar(texto(i, "url"), 500);
            if (url == null || url.isBlank() || "INATIVO".equals(texto(i, "situacao"))) continue;
            jdbc.update("INSERT INTO PRODUTO_IMAGEM (ID_PRODUTO, CAMINHO, HASH_ARQUIVO, PRINCIPAL, ORDEM_EXIBICAO, SITUACAO) VALUES (?,?,?,?,?,'A')",
                    produtoId, url, limitar(texto(i, "hashArquivo"), 64), i.path("principal").asBoolean(false) ? "S" : "N",
                    i.hasNonNull("ordem") ? i.get("ordem").asInt() : 0);
        }
    }

    /**
     * Faixas de preço (atacado/promoção) vêm inteiras a cada alteração do
     * produto: as locais são trocadas pelas do ERP.
     */
    private void substituirFaixasPreco(long produtoId, JsonNode faixas) {
        jdbc.update("DELETE FROM PRODUTO_FAIXA_PRECO WHERE ID_PRODUTO = ?", produtoId);
        if (!faixas.isArray()) return;
        for (JsonNode f : faixas) {
            jdbc.update("INSERT INTO PRODUTO_FAIXA_PRECO (ID_PRODUTO, QUANTIDADE_MINIMA, VALOR_UNITARIO, ROTULO, DATA_INICIO, "
                            + "DATA_FIM, ATIVO) VALUES (?,?,?,?,?,?,?)",
                    produtoId, decimal(f, "quantidadeMinima"), decimal(f, "valorUnitario"), limitar(texto(f, "rotulo"), 30),
                    data(f, "dataInicio"), data(f, "dataFim"), "INATIVO".equals(texto(f, "situacao")) ? "N" : "S");
        }
    }


    /**
     * Produto do PDV ainda sem vínculo ({@code ID_ERP} nulo) com o mesmo GTIN do produto do ERP: vincula (ele passa a ser
     * o mesmo produto, mantendo o ID local que as vendas antigas referenciam). Sem isso a massa de teste do PDV e o
     * cadastro do ERP viravam dois produtos com o mesmo código de barras e o caixa bipava o errado (sem as faixas do ERP).
     * GTIN em branco nunca casa. Havendo mais de um candidato, vincula o de menor ID.
     */
    private Long adotarPorGtin(String gtin, long idErp) {
        if (gtin == null || gtin.isBlank()) return null;
        Long id = primeiroId("SELECT ID FROM PRODUTO WHERE GTIN = ? AND ID_ERP IS NULL ORDER BY ID LIMIT 1", gtin);
        if (id == null) return null;
        jdbc.update("UPDATE PRODUTO SET ID_ERP = ? WHERE ID = ?", idErp, id);
        LOGGER.info("Produto local #{} (GTIN {}) vinculado ao produto #{} do ERP.", id, gtin, idErp);
        return id;
    }

    /** Subgrupo de reserva para produto novo sem classificação e sem padrão configurado. */
    private Long subgrupoImportado() {
        return subgrupoPorNome("Importado do ERP", "Geral");
    }

    /** Grupo e subgrupo vêm pelo nome: acha (sem diferenciar maiúsculas) ou cria. {@code null} se o ERP não mandou o subgrupo. */
    private Long subgrupoPorNome(String grupo, String subgrupo) {
        if (subgrupo == null || subgrupo.isBlank()) return null;
        String nomeGrupo = limitar(grupo == null || grupo.isBlank() ? "Importado do ERP" : grupo.trim(), 100);
        Long grupoId = primeiroId("SELECT ID FROM PRODUTO_GRUPO WHERE UPPER(NOME) = ? ORDER BY ID LIMIT 1", nomeGrupo.toUpperCase(Locale.ROOT));
        if (grupoId == null) grupoId = inserir("INSERT INTO PRODUTO_GRUPO (NOME) VALUES (?)", new Object[]{nomeGrupo});
        String nomeSub = limitar(subgrupo.trim(), 100);
        Long subId = primeiroId("SELECT ID FROM PRODUTO_SUBGRUPO WHERE ID_PRODUTO_GRUPO = ? AND UPPER(NOME) = ? ORDER BY ID LIMIT 1",
                grupoId, nomeSub.toUpperCase(Locale.ROOT));
        return subId != null ? subId : inserir("INSERT INTO PRODUTO_SUBGRUPO (ID_PRODUTO_GRUPO, NOME) VALUES (?,?)", new Object[]{grupoId, nomeSub});
    }

    /** O tipo tem código fiscal próprio no PDV: só casa por descrição com um que já existe, não cria. */
    private Long tipoPorDescricao(String descricao) {
        if (descricao == null || descricao.isBlank()) return null;
        return primeiroId("SELECT ID FROM PRODUTO_TIPO WHERE UPPER(DESCRICAO) = ? ORDER BY ID LIMIT 1", descricao.trim().toUpperCase(Locale.ROOT));
    }

    private Long primeiroId(String sql, Object... args) {
        List<Long> ids = jdbc.queryForList(sql, Long.class, args);
        return ids.isEmpty() ? null : ids.get(0);
    }

    private Long unidadePorSigla(String sigla) {
        String chave = sigla == null || sigla.isBlank() ? "UN" : sigla.trim().toUpperCase(Locale.ROOT);
        List<Long> ids = jdbc.queryForList("SELECT ID FROM PRODUTO_UNIDADE WHERE UPPER(SIGLA) = ? ORDER BY ID LIMIT 1", Long.class, chave);
        if (!ids.isEmpty()) return ids.get(0);
        return inserir("INSERT INTO PRODUTO_UNIDADE (SIGLA, DESCRICAO, PODE_FRACIONAR) VALUES (?,?,?)",
                new Object[]{limitar(chave, 10), "Importada do ERP", UNIDADES_FRACIONAVEIS.contains(chave) ? "S" : "N"});
    }

    // ================================================================ saldo de estoque

    /**
     * Saldo que o ERP tem da loja para o produto (compra recebida, ajuste, inventário feitos lá). O ERP só enxerga
     * os movimentos do PDV que já aceitou, então o saldo local passa a ser
     * {@code saldo do ERP + efeito dos movimentos locais ainda não aceitos}: venda feita offline não é desfeita.
     * Não gera movimento no ledger (seria reenviado ao ERP e contado duas vezes). Produto ainda não vinculado é
     * ignorado: o pull de produto traz o saldo na carga inicial. Sem {@code envio.a-partir-de} não reconcilia,
     * porque sem envio o ERP nunca saberia das vendas locais.
     */
    public void importarSaldo(JsonNode s) {
        if (envioAPartirDe == null) return;
        Long idLocal = idLocal("PRODUTO", s.path("produtoId").asLong());
        BigDecimal saldoErp = decimal(s, "quantidadeDisponivel");
        if (idLocal == null || saldoErp == null) return;
        BigDecimal pendente = jdbc.queryForObject("SELECT COALESCE(SUM(CASE m.TIPO_MOVIMENTO WHEN 'E' THEN m.QUANTIDADE "
                + "WHEN 'D' THEN m.QUANTIDADE WHEN 'S' THEN -m.QUANTIDADE WHEN 'P' THEN -m.QUANTIDADE "
                + "WHEN 'A' THEN m.QUANTIDADE_NOVA - m.QUANTIDADE_ANTERIOR ELSE 0 END), 0) FROM ESTOQUE_MOVIMENTO m "
                + "WHERE m.ID_PRODUTO = ? AND m.DATA_MOVIMENTO >= ? AND NOT EXISTS (SELECT 1 FROM SINCRONIZACAO_ENVIO e "
                + "WHERE e.TIPO_REGISTRO = 'ESTOQUE_MOVIMENTO' AND e.ID_LOCAL = m.ID AND e.STATUS = 'E')",
                BigDecimal.class, idLocal, Date.valueOf(envioAPartirDe));
        jdbc.update("UPDATE PRODUTO SET QUANTIDADE_ESTOQUE = ? WHERE ID = ?", saldoErp.add(pendente), idLocal);
    }

    // ================================================================ cliente

    public void importarCliente(JsonNode c) {
        long idErp = c.path("id").asLong();
        Long idLocal = idLocal("CLIENTE", idErp);
        if (idLocal == null && "INATIVO".equals(texto(c, "situacao"))) return;

        JsonNode endereco = principal(c.path("enderecos"));
        String telefone = null;
        String celular = null;
        for (JsonNode t : c.path("telefones")) {
            if ("CELULAR".equals(texto(t, "tipoTelefone"))) {
                if (celular == null) celular = limitar(texto(t, "numero"), 15);
            } else if (telefone == null) {
                telefone = limitar(texto(t, "numero"), 15);
            }
        }
        Object[] valores = {
                limitar(texto(c, "nome"), 150), limitar(texto(c, "email"), 250), limitar(texto(c, "url"), 250),
                limitar(texto(c, "documento"), 14), primeiraLetra(texto(c, "tipoPessoa")),
                limitar(texto(endereco, "logradouro"), 250), limitar(texto(endereco, "numero"), 10),
                limitar(texto(endereco, "complemento"), 100), limitar(texto(endereco, "cep"), 8),
                limitar(texto(endereco, "bairro"), 100), limitar(texto(endereco, "municipio"), 100), limitar(texto(endereco, "uf"), 2),
                endereco.hasNonNull("codigoIbgeMunicipio") ? endereco.get("codigoIbgeMunicipio").asInt() : null,
                endereco.hasNonNull("codigoIbgeUf") ? endereco.get("codigoIbgeUf").asInt() : null,
                telefone, celular, primeiraLetra(texto(c, "fidelidadeAviso")),
                c.hasNonNull("fidelidadeQuantidade") ? c.get("fidelidadeQuantidade").asInt() : null,
                decimal(c, "fidelidadeValor"), decimal(c, "limiteCredito")
        };
        String colunas = "NOME, EMAIL, URL, CPF_CNPJ, TIPO_PESSOA, LOGRADOURO, NUMERO, COMPLEMENTO, CEP, BAIRRO, CIDADE, UF, "
                + "CODIGO_IBGE_CIDADE, CODIGO_IBGE_UF, TELEFONE, CELULAR, FIDELIDADE_AVISO, FIDELIDADE_QUANTIDADE, "
                + "FIDELIDADE_VALOR, FIADO_VALOR_TETO";
        if (idLocal != null) {
            jdbc.update("UPDATE CLIENTE SET " + colunas.replace(", ", " = ?, ") + " = ? WHERE ID = ?", concat(valores, idLocal));
        } else {
            inserir("INSERT INTO CLIENTE (" + colunas + ", DATA_CADASTRO, ID_ERP) VALUES (" + marcadores(valores.length + 2) + ")",
                    concat(valores, Date.valueOf(LocalDate.now()), idErp));
        }
    }

    // ================================================================ forma de pagamento

    public void importarFormaPagamento(JsonNode f) {
        long idErp = f.path("id").asLong();
        Long idLocal = idLocal("PDV_TIPO_PAGAMENTO", idErp);
        if (idLocal == null && "INATIVO".equals(texto(f, "situacao"))) return;
        Object[] valores = {
                limitar(texto(f, "codigo"), 3), limitar(texto(f, "descricao"), 20), limitar(texto(f, "icone"), 50),
                simNao(f, "tef"), simNao(f, "imprimeVinculado"), simNao(f, "permiteTroco"),
                traduzir(TEF_TIPO_GP, texto(f, "tefTipoGp"), "N"), simNao(f, "geraParcelas"),
                limitar(texto(f, "codigoPagamentoNfce"), 2)
        };
        String colunas = "CODIGO, DESCRICAO, ICONE, TEF, IMPRIME_VINCULADO, PERMITE_TROCO, TEF_TIPO_GP, GERA_PARCELAS, "
                + "CODIGO_PAGAMENTO_NFCE";
        if (idLocal != null) {
            jdbc.update("UPDATE PDV_TIPO_PAGAMENTO SET " + colunas.replace(", ", " = ?, ") + " = ? WHERE ID = ?", concat(valores, idLocal));
        } else {
            inserir("INSERT INTO PDV_TIPO_PAGAMENTO (" + colunas + ", ID_ERP) VALUES (" + marcadores(valores.length + 1) + ")",
                    concat(valores, idErp));
        }
    }

    // ================================================================ operador

    /** {@code ID_ERP} do operador = {@code usuarioId} do ERP; do colaborador = {@code colaboradorId} (quando houver). */
    public void importarOperador(JsonNode o) {
        long usuarioId = o.path("usuarioId").asLong();
        String login = limitar(texto(o, "login"), 20);
        String nivel = primeiraLetra(texto(o, "nivelAutorizacao"));
        boolean podeLogar = o.path("ativo").asBoolean(false) && !o.path("bloqueado").asBoolean(false);
        String senha = texto(o, "senhaHash");
        if (senha == null || !podeLogar) {
            senha = "!" + (senha == null ? "" : senha); // nunca casa no BCrypt: bloqueia o login local
        }

        Long operadorLocal = idLocal("PDV_OPERADOR", usuarioId);
        if (operadorLocal == null && login != null) { // operador criado no PDV antes da sincronização: vincula em vez de duplicar
            operadorLocal = jdbc.query("SELECT ID FROM PDV_OPERADOR WHERE LOGIN = ? AND ID_ERP IS NULL",
                    rs -> rs.next() ? rs.getLong(1) : null, login);
            if (operadorLocal != null) {
                jdbc.update("UPDATE PDV_OPERADOR SET ID_ERP = ? WHERE ID = ?", usuarioId, operadorLocal);
            }
        }
        // o login é único: quem ainda o tiver (usuário recriado ou renomeado no ERP) perde o acesso, mas mantém o histórico
        jdbc.update("UPDATE PDV_OPERADOR SET LOGIN = NULL, SENHA = '!' WHERE LOGIN = ? AND NOT (ID <=> ?)", login, operadorLocal);
        Long colaboradorErp = o.hasNonNull("colaboradorId") ? o.get("colaboradorId").asLong() : null;
        Long colaboradorLocal = colaboradorErp != null ? idLocal("COLABORADOR", colaboradorErp) : null;
        if (colaboradorLocal == null && operadorLocal != null) {
            colaboradorLocal = jdbc.queryForObject("SELECT ID_COLABORADOR FROM PDV_OPERADOR WHERE ID = ?", Long.class, operadorLocal);
        }
        if (colaboradorLocal == null) {
            colaboradorLocal = inserir("INSERT INTO COLABORADOR (NOME, NIVEL_AUTORIZACAO, ID_ERP) VALUES (?,?,?)",
                    new Object[]{login, nivel, colaboradorErp});
        } else {
            jdbc.update("UPDATE COLABORADOR SET NIVEL_AUTORIZACAO = ? WHERE ID = ?", nivel, colaboradorLocal);
        }

        if (operadorLocal != null) {
            jdbc.update("UPDATE PDV_OPERADOR SET ID_COLABORADOR = ?, LOGIN = ?, SENHA = ? WHERE ID = ?",
                    colaboradorLocal, login, limitar(senha, 100), operadorLocal);
        } else {
            inserir("INSERT INTO PDV_OPERADOR (ID_COLABORADOR, LOGIN, SENHA, ID_ERP) VALUES (?,?,?,?)",
                    new Object[]{colaboradorLocal, login, limitar(senha, 100), usuarioId});
        }
    }

    // ================================================================ configuração da loja

    /**
     * Mesas/comandas/delivery na {@code LOJA_CONFIGURACAO} (linha única) e a
     * política comercial de desconto/acréscimo em todo {@code PDV_CONFIGURACAO}
     * do terminal — política da matriz, não digitada caixa a caixa.
     */
    public void importarConfiguracaoLoja(JsonNode c) {
        // PDV instalado do zero (Flyway) nasce sem a linha única da loja: sem ela o UPDATE abaixo não altera nada e a
        // configuração do ERP seria descartada em silêncio.
        jdbc.update("INSERT INTO LOJA_CONFIGURACAO (TIPO_ESTABELECIMENTO) SELECT 'VAREJO' FROM DUAL "
                + "WHERE NOT EXISTS (SELECT 1 FROM LOJA_CONFIGURACAO)");
        jdbc.update("UPDATE LOJA_CONFIGURACAO SET PERMITE_MESAS = ?, PERMITE_COMANDAS = ?, PERMITE_DELIVERY = ?, "
                        + "MODO_COMANDA = COALESCE(?, MODO_COMANDA), PERMITE_MESA_AVULSA = ?",
                simNao(c, "permiteMesas"), simNao(c, "permiteComandas"), simNao(c, "permiteDelivery"),
                primeiraLetra(texto(c, "modoComanda")), simNao(c, "permiteMesaAvulsa"));
        importarEmitente(c.path("emitente"));
        // Caixa ainda sem configuração própria nasce já com a política do ERP (antes ela só valia para quem tinha linha).
        jdbc.update("INSERT INTO PDV_CONFIGURACAO (ID_PDV_CAIXA) SELECT c.ID FROM PDV_CAIXA c "
                + "WHERE NOT EXISTS (SELECT 1 FROM PDV_CONFIGURACAO g WHERE g.ID_PDV_CAIXA = c.ID)");
        int caixasConfigurados = jdbc.update("UPDATE PDV_CONFIGURACAO SET LIMITE_DESCONTO_ITEM_PERCENTUAL = ?, LIMITE_DESCONTO_VENDA_PERCENTUAL = ?, "
                        + "LIMITE_DESCONTO_VENDA_VALOR = ?, LIMITE_ACRESCIMO_ITEM_PERCENTUAL = ?, "
                        + "LIMITE_ACRESCIMO_VENDA_PERCENTUAL = ?, PERMITE_DESCONTO_ACIMA_LIMITE = ?",
                decimal(c, "limiteDescontoItemPercentual"), decimal(c, "limiteDescontoVendaPercentual"),
                decimal(c, "limiteDescontoVendaValor"), decimal(c, "limiteAcrescimoItemPercentual"),
                decimal(c, "limiteAcrescimoVendaPercentual"), simNao(c, "permiteDescontoAcimaLimite"));
        if (caixasConfigurados == 0) {
            LOGGER.warn("Política de desconto/acréscimo do ERP não aplicada: nenhum caixa tem PDV_CONFIGURACAO neste terminal. "
                    + "Os limites seguem nos padrões do PDV até o caixa ser configurado.");
        }
    }

    /**
     * Dados fiscais do emitente (CNPJ, IE, razão social, CRT, endereço) vindos da Empresa do ERP — a NFC-e sai com eles.
     * Campo em branco no ERP não apaga o que já está no terminal. Certificado e senha nunca vêm do ERP (instalados no terminal).
     */
    void importarEmitente(JsonNode e) {
        if (e == null || e.isMissingNode() || e.isNull() || soDigitos(texto(e, "cnpj")) == null) {
            LOGGER.warn("ERP não enviou o emitente fiscal desta loja: NFC-e segue com os dados já gravados no terminal.");
            return;
        }
        jdbc.update("UPDATE LOJA_CONFIGURACAO SET CNPJ = COALESCE(?, CNPJ), INSCRICAO_ESTADUAL = COALESCE(?, INSCRICAO_ESTADUAL), "
                        + "RAZAO_SOCIAL = COALESCE(?, RAZAO_SOCIAL), NOME_FANTASIA = COALESCE(?, NOME_FANTASIA), CRT = COALESCE(?, CRT), "
                        + "LOGRADOURO = COALESCE(?, LOGRADOURO), NUMERO = COALESCE(?, NUMERO), COMPLEMENTO = COALESCE(?, COMPLEMENTO), "
                        + "BAIRRO = COALESCE(?, BAIRRO), CEP = COALESCE(?, CEP), CODIGO_IBGE_CIDADE = COALESCE(?, CODIGO_IBGE_CIDADE), "
                        + "CIDADE = COALESCE(?, CIDADE), CODIGO_IBGE_UF = COALESCE(?, CODIGO_IBGE_UF), UF = COALESCE(?, UF), "
                        + "TELEFONE = COALESCE(?, TELEFONE)",
                soDigitos(texto(e, "cnpj")), limitar(texto(e, "inscricaoEstadual"), 20), limitar(texto(e, "razaoSocial"), 150),
                limitar(texto(e, "nomeFantasia"), 150), limitar(texto(e, "crt"), 1), limitar(texto(e, "logradouro"), 150),
                limitar(texto(e, "numero"), 10), limitar(texto(e, "complemento"), 100), limitar(texto(e, "bairro"), 100),
                soDigitos(texto(e, "cep")), inteiro(e, "codigoIbgeMunicipio"), limitar(texto(e, "municipio"), 100),
                inteiro(e, "codigoIbgeUf"), limitar(texto(e, "uf"), 2), limitar(soDigitos(texto(e, "telefone")), 15));
    }

    private static String soDigitos(String v) {
        if (v == null) return null;
        String d = v.replaceAll("\\D", "");
        return d.isEmpty() ? null : d;
    }

    private static Integer inteiro(JsonNode n, String campo) {
        JsonNode v = n.path(campo);
        return v.isNumber() ? v.asInt() : null;
    }

    // ================================================================ utilitários

    private Long idLocal(String tabela, long idErp) {
        List<Long> ids = jdbc.queryForList("SELECT ID FROM " + tabela + " WHERE ID_ERP = ?", Long.class, idErp);
        return ids.isEmpty() ? null : ids.get(0);
    }

    private long inserir(String sql, Object[] valores) {
        KeyHolder chave = new GeneratedKeyHolder();
        jdbc.update(conexao -> {
            PreparedStatement ps = conexao.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < valores.length; i++) ps.setObject(i + 1, valores[i]);
            return ps;
        }, chave);
        return chave.getKey().longValue();
    }

    private static JsonNode principal(JsonNode lista) {
        if (!lista.isArray() || lista.isEmpty()) return com.fasterxml.jackson.databind.node.MissingNode.getInstance();
        for (JsonNode item : lista) {
            if (item.path("principal").asBoolean(false)) return item;
        }
        return lista.get(0);
    }

    private static Object[] concat(Object[] base, Object... extra) {
        Object[] r = new Object[base.length + extra.length];
        System.arraycopy(base, 0, r, 0, base.length);
        System.arraycopy(extra, 0, r, base.length, extra.length);
        return r;
    }

    private static String marcadores(int n) {
        return String.join(",", java.util.Collections.nCopies(n, "?"));
    }

    /** {@code Map.of} lança NPE em {@code get(null)}: campo ausente no ERP cai no padrão. */
    private static String traduzir(Map<String, String> mapa, String chave, String padrao) {
        return chave == null ? padrao : mapa.getOrDefault(chave, padrao);
    }

    static String texto(JsonNode n, String campo) {
        JsonNode v = n.path(campo);
        return v.isMissingNode() || v.isNull() || v.asText().isBlank() ? null : v.asText();
    }

    private static BigDecimal decimal(JsonNode n, String campo) {
        JsonNode v = n.path(campo);
        return v.isMissingNode() || v.isNull() ? null : v.decimalValue();
    }

    private static Date data(JsonNode n, String campo) {
        String v = texto(n, campo);
        return v == null ? null : Date.valueOf(LocalDate.parse(v));
    }

    private static String simNao(JsonNode n, String campo) {
        return n.path(campo).asBoolean(false) ? "S" : "N";
    }

    static String primeiraLetra(String v) {
        return v == null ? null : v.substring(0, 1).toUpperCase(Locale.ROOT);
    }

    static String semPrefixo(String v, String prefixo) {
        return v == null ? null : v.startsWith(prefixo) ? v.substring(prefixo.length()) : v;
    }

    private static String limitar(String v, int max) {
        return v == null ? null : v.length() <= max ? v : v.substring(0, max);
    }
}
