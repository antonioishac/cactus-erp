package br.com.cactusdigital.erp.agentes.qualidade;

import br.com.cactusdigital.erp.agentes.cliente.ProdutoQualidade;
import br.com.cactusdigital.erp.agentes.cliente.ReferenciaCadastro;
import br.com.cactusdigital.erp.agentes.qualidade.Achado.Pendencia;
import br.com.cactusdigital.erp.agentes.qualidade.ProblemaQualidade.Campo;
import br.com.cactusdigital.erp.agentes.qualidade.ProblemaQualidade.Origem;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Regras determinísticas de qualidade de um produto (o modelo não decide nada aqui). Cada regra devolve o problema e,
 * quando a regra resolve, o valor sugerido. O que a regra não resolve (categoria, marca, descrição ilegível) sai com
 * {@link Pendencia} para o serviço perguntar ao modelo dentro do teto de custo. NCM sugerido ainda precisa existir na
 * tabela de NCM ({@link Pendencia#NCM_NA_TABELA}).
 */
public final class AvaliadorQualidade {

    private static final Pattern NCM = Pattern.compile("\\d{8}");
    private static final Pattern QUANTIDADE_NO_NOME = Pattern.compile("(?i)\\b\\d+(?:[.,]\\d+)?\\s?(ml|l|kg|g|mg)\\b");
    private static final Pattern GRANEL = Pattern.compile("(?i)\\bgranel\\b|(?:^|\\s)kg\\.?$");
    private static final java.util.Set<String> UNIDADES_DISCRETAS = java.util.Set.of("UN", "UND", "PC", "PCT", "CX");
    private static final java.util.Set<String> UNIDADES_PESO = java.util.Set.of("KG", "G", "L", "ML");

    private AvaliadorQualidade() {
    }

    public static List<Achado> avaliar(ProdutoQualidade p, Referencias refs) {
        List<Achado> achados = new ArrayList<>();
        ncm(p).ifPresent(achados::add);
        gtin(p).ifPresent(achados::add);
        descricao(p).ifPresent(achados::add);
        unidade(p, refs).ifPresent(achados::add);
        categoria(p, refs).ifPresent(achados::add);
        marca(p, refs).ifPresent(achados::add);
        return achados;
    }

    static Optional<Achado> ncm(ProdutoQualidade p) {
        String atual = p.ncmCodigo();
        if (atual != null && NCM.matcher(atual).matches()) {
            return Optional.empty();
        }
        String digitos = atual == null ? "" : atual.replaceAll("\\D", "");
        if (digitos.length() == 7) {
            digitos = "0" + digitos; // o zero à esquerda dos capítulos 01 a 09 costuma se perder
        }
        if (NCM.matcher(digitos).matches()) {
            return Optional.of(new Achado(p.id(), p.nome(), ProblemaQualidade.NCM_INVALIDO, Campo.NCM, atual, digitos, null, Origem.REGRA, null,
                    "NCM \"" + atual + "\" fora do formato de 8 dígitos; o código " + digitos + " é o mesmo sem a formatação.", Pendencia.NCM_NA_TABELA));
        }
        return Optional.of(Achado.sinal(p, ProblemaQualidade.NCM_INVALIDO, Campo.NCM, atual, atual == null || atual.isBlank()
                ? "Produto sem NCM: o código fiscal precisa ser informado manualmente."
                : "NCM \"" + atual + "\" não tem os 8 dígitos exigidos e não há correção segura: informe o código correto."));
    }

    static Optional<Achado> gtin(ProdutoQualidade p) {
        String atual = p.gtin();
        if (atual == null || atual.isBlank() || GtinValidador.valido(atual)) {
            return Optional.empty();
        }
        String limpo = GtinValidador.limpar(atual);
        if (!limpo.equals(atual) && GtinValidador.valido(limpo)) {
            return Optional.of(new Achado(p.id(), p.nome(), ProblemaQualidade.GTIN_INVALIDO, Campo.GTIN, atual, limpo, null, Origem.REGRA, null,
                    "O GTIN tem separadores; sem eles (" + limpo + ") o dígito verificador confere.", Pendencia.NENHUMA));
        }
        String motivo;
        if (limpo.matches("\\d{8}|\\d{12,14}")) {
            int esperado = GtinValidador.digitoVerificador(limpo.substring(0, limpo.length() - 1));
            motivo = "Dígito verificador não confere (esperado " + esperado + "): confira o código de barras na embalagem.";
        } else {
            motivo = "GTIN deve ter 8, 12, 13 ou 14 dígitos numéricos: confira o código de barras na embalagem.";
        }
        return Optional.of(Achado.sinal(p, ProblemaQualidade.GTIN_INVALIDO, Campo.GTIN, atual, motivo));
    }

    static Optional<Achado> descricao(ProdutoQualidade p) {
        String atual = p.nome();
        if (atual == null || atual.isBlank()) {
            return Optional.empty();
        }
        String ajustada = NormalizadorDescricao.normalizar(atual);
        boolean mudou = !ajustada.equals(atual) && ajustada.length() <= 150;
        boolean suspeita = NormalizadorDescricao.suspeita(ajustada);
        if (!mudou && !suspeita) {
            return Optional.empty();
        }
        String justificativa = mudou
                ? "Descrição fora do padrão (caixa, espaços ou abreviações): ajustada por regra."
                : "A descrição tem símbolos ou palavras ilegíveis que a regra não corrige.";
        return Optional.of(new Achado(p.id(), p.nome(), ProblemaQualidade.DESCRICAO_FORA_PADRAO, Campo.NOME, atual,
                mudou ? ajustada : null, null, Origem.REGRA, null, justificativa, suspeita ? Pendencia.DESCRICAO : Pendencia.NENHUMA));
    }

    static Optional<Achado> unidade(ProdutoQualidade p, Referencias refs) {
        String sigla = p.produtoUnidadeSigla() == null ? "" : p.produtoUnidadeSigla().trim().toUpperCase();
        String nome = p.nome() == null ? "" : p.nome();
        String alvo = null;
        String motivo = null;
        if (UNIDADES_DISCRETAS.contains(sigla) && GRANEL.matcher(nome.strip()).find()) {
            alvo = "KG";
            motivo = "O nome indica venda a granel/por quilo, mas a unidade é " + sigla + ".";
        } else if (UNIDADES_PESO.contains(sigla) && p.codigoBalanca() == null && QUANTIDADE_NO_NOME.matcher(nome).find()) {
            alvo = "UN";
            motivo = "O nome traz a quantidade da embalagem (produto embalado, sem código de balança), mas a unidade é " + sigla + ".";
        }
        if (alvo == null) {
            return Optional.empty();
        }
        Optional<ReferenciaCadastro> destino = refs.unidadePorSigla(alvo);
        if (destino.isEmpty()) {
            return Optional.of(Achado.sinal(p, ProblemaQualidade.UNIDADE_INCOERENTE, Campo.UNIDADE, sigla, motivo
                    + " A unidade " + alvo + " não existe no cadastro."));
        }
        return Optional.of(new Achado(p.id(), p.nome(), ProblemaQualidade.UNIDADE_INCOERENTE, Campo.UNIDADE, sigla, alvo,
                destino.get().id(), Origem.REGRA, null, motivo, Pendencia.NENHUMA));
    }

    static Optional<Achado> categoria(ProdutoQualidade p, Referencias refs) {
        if (p.produtoSubgrupoId() != null && !Referencias.placeholder(p.produtoSubgrupoNome())) {
            return Optional.empty();
        }
        String atual = p.produtoSubgrupoNome();
        Optional<ReferenciaCadastro> achado = Referencias.acharNoNome(p.nome(), refs.subgrupos());
        if (achado.isPresent()) {
            return Optional.of(new Achado(p.id(), p.nome(), ProblemaQualidade.SEM_CATEGORIA, Campo.SUBGRUPO, atual, achado.get().nome(),
                    achado.get().id(), Origem.REGRA, null, "O nome do produto cita a categoria \"" + achado.get().nome() + "\".", Pendencia.NENHUMA));
        }
        return Optional.of(new Achado(p.id(), p.nome(), ProblemaQualidade.SEM_CATEGORIA, Campo.SUBGRUPO, atual, null, null, Origem.REGRA, null,
                "Produto sem categoria (subgrupo) definida.", Pendencia.CATEGORIA));
    }

    static Optional<Achado> marca(ProdutoQualidade p, Referencias refs) {
        if (p.produtoMarcaId() != null && !Referencias.placeholder(p.produtoMarcaNome())) {
            return Optional.empty();
        }
        String atual = p.produtoMarcaNome();
        Optional<ReferenciaCadastro> achado = Referencias.acharNoNome(p.nome(), refs.marcas());
        if (achado.isPresent()) {
            return Optional.of(new Achado(p.id(), p.nome(), ProblemaQualidade.SEM_MARCA, Campo.MARCA, atual, achado.get().nome(),
                    achado.get().id(), Origem.REGRA, null, "O nome do produto cita a marca \"" + achado.get().nome() + "\".", Pendencia.NENHUMA));
        }
        return Optional.of(new Achado(p.id(), p.nome(), ProblemaQualidade.SEM_MARCA, Campo.MARCA, atual, null, null, Origem.REGRA, null,
                "Produto sem marca definida.", Pendencia.MARCA));
    }
}
