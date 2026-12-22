package br.com.cactusdigital.erp.agentes.qualidade;

import br.com.cactusdigital.erp.agentes.cliente.ReferenciaCadastro;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/** Tabelas de apoio do cadastro (unidades, marcas e subgrupos) e as buscas por nome que as regras usam. */
public record Referencias(List<ReferenciaCadastro> unidades, List<ReferenciaCadastro> marcas, List<ReferenciaCadastro> subgrupos) {

    private static final Set<String> PLACEHOLDERS = Set.of("sem grupo", "sem categoria", "sem marca", "sem subgrupo", "geral",
            "diversos", "diversas", "outros", "outras", "indefinido", "indefinida", "nao classificado", "generico", "generica", "n a", "na");

    public static Referencias vazias() {
        return new Referencias(List.of(), List.of(), List.of());
    }

    public Optional<ReferenciaCadastro> unidadePorSigla(String sigla) {
        return unidades.stream().filter(u -> u.sigla() != null && u.sigla().equalsIgnoreCase(sigla)).findFirst();
    }

    /** Valor de cadastro que na prática quer dizer "não informado" (SEM MARCA, DIVERSOS, GERAL...). */
    public static boolean placeholder(String nome) {
        return nome == null || nome.isBlank() || PLACEHOLDERS.contains(chave(nome));
    }

    /** Opção que aparece como palavra inteira no nome do produto; a de nome mais longo vence e empate é ambíguo (vazio). */
    public static Optional<ReferenciaCadastro> acharNoNome(String nomeProduto, List<ReferenciaCadastro> opcoes) {
        String nome = " " + chave(nomeProduto) + " ";
        List<ReferenciaCadastro> melhores = new ArrayList<>();
        int melhorTamanho = 0;
        for (ReferenciaCadastro o : opcoes) {
            String k = chave(o.nome());
            if (k.length() < 4 || placeholder(o.nome()) || !nome.contains(" " + k + " ")) {
                continue;
            }
            if (k.length() > melhorTamanho) {
                melhorTamanho = k.length();
                melhores.clear();
            }
            if (k.length() == melhorTamanho) {
                melhores.add(o);
            }
        }
        return melhores.size() == 1 ? Optional.of(melhores.get(0)) : Optional.empty();
    }

    static String chave(String texto) {
        if (texto == null) {
            return "";
        }
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ").strip();
    }
}
