package br.com.cactusdigital.erp.agentes.qualidade;

import br.com.cactusdigital.erp.agentes.cliente.ReferenciaCadastro;
import br.com.cactusdigital.erp.agentes.llm.ModeloLinguagem;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Único ponto em que o modelo entra no agente de qualidade, e só quando a regra não resolveu: escolher categoria ou
 * marca ENTRE as opções que já existem no cadastro, ou reescrever uma descrição ilegível. Privacidade: o prompt leva
 * só a descrição do produto e os nomes das opções — nunca código interno, GTIN, id, preço, fornecedor ou dado de
 * pessoa. A resposta é validada (opção que existe; descrição que preserva todos os números do original); falha ou
 * resposta fora do formato = sem sugestão.
 */
@Component
public class SugestaoModelo {

    private static final Logger log = LoggerFactory.getLogger(SugestaoModelo.class);
    private static final Pattern NUMERO = Pattern.compile("\\d+");
    private static final String SISTEMA_ESCOLHA = "Você classifica produtos de varejo. Dada a descrição do produto e uma lista numerada "
            + "de opções, responda SOMENTE com o número da opção mais adequada, ou 0 se nenhuma servir. Não explique.";
    private static final String SISTEMA_DESCRICAO = "Você padroniza descrições de produtos de varejo em português. Reescreva a descrição "
            + "recebida de forma legível (palavras por extenso, caixa de título, medidas como 500g, 350ml, 2L), sem inventar marca, "
            + "sabor ou medida que não estejam no texto e mantendo todos os números. Responda SOMENTE com a descrição, em uma linha.";

    /** Escolhe uma das opções (nunca fora da lista). */
    public Optional<ReferenciaCadastro> escolher(ModeloLinguagem modelo, String tipo, String nomeProduto, List<ReferenciaCadastro> opcoes) {
        if (opcoes.isEmpty()) {
            return Optional.empty();
        }
        try {
            String resposta = modelo.responder(SISTEMA_ESCOLHA, descreverEscolha(tipo, nomeProduto, opcoes)).texto();
            Matcher numero = resposta == null ? null : NUMERO.matcher(resposta);
            if (numero == null || !numero.find()) {
                return Optional.empty();
            }
            int indice = Integer.parseInt(numero.group());
            return indice >= 1 && indice <= opcoes.size() ? Optional.of(opcoes.get(indice - 1)) : Optional.empty();
        } catch (RuntimeException e) {
            log.info("Modelo indisponível para escolher {}; fica sem sugestão: {}", tipo, e.getMessage());
            return Optional.empty();
        }
    }

    /** Descrição limpa; só vale se couber no cadastro, vier em uma linha e preservar os números do original. */
    public Optional<String> limparDescricao(ModeloLinguagem modelo, String descricao) {
        try {
            String texto = modelo.responder(SISTEMA_DESCRICAO, "Descrição: " + descricao).texto();
            if (texto == null || texto.isBlank()) {
                return Optional.empty();
            }
            String limpo = texto.strip().replaceAll("^[\"'“”]+|[\"'“”]+$", "").replaceAll("\\s+", " ");
            if (limpo.isBlank() || limpo.length() > 150 || limpo.equals(descricao) || NormalizadorDescricao.suspeita(limpo)
                    || !preservaNumeros(descricao, limpo)) {
                return Optional.empty();
            }
            return Optional.of(limpo);
        } catch (RuntimeException e) {
            log.info("Modelo indisponível para limpar a descrição; fica sem sugestão: {}", e.getMessage());
            return Optional.empty();
        }
    }

    static String descreverEscolha(String tipo, String nomeProduto, List<ReferenciaCadastro> opcoes) {
        StringBuilder sb = new StringBuilder("Descrição do produto: ").append(nomeProduto).append("\nEscolha a ").append(tipo)
                .append(":\n");
        for (int i = 0; i < opcoes.size(); i++) {
            sb.append(i + 1).append(". ").append(opcoes.get(i).nome()).append('\n');
        }
        return sb.toString();
    }

    private static boolean preservaNumeros(String original, String nova) {
        List<String> faltando = new ArrayList<>();
        Matcher m = NUMERO.matcher(original);
        while (m.find()) {
            faltando.add(m.group());
        }
        Matcher n = NUMERO.matcher(nova);
        List<String> presentes = new ArrayList<>();
        while (n.find()) {
            presentes.add(n.group());
        }
        return presentes.containsAll(faltando);
    }
}
