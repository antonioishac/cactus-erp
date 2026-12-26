package br.com.cactusdigital.erp.producao.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.producao.dto.AlertaMargemResponse;
import br.com.cactusdigital.erp.producao.dto.PrecoResponse;
import br.com.cactusdigital.erp.producao.entity.FichaTecnica;
import br.com.cactusdigital.erp.producao.repository.FichaTecnicaRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Regra determinística, calculada na consulta: o custo é o do momento, então a alta de um insumo aparece sem job.
 * Sem transação própria para que a falha de uma ficha não derrube as demais.
 */
@Service
@RequiredArgsConstructor
public class AlertaMargemService {

    /** Cada ficha custa chamadas ao cadastro e ao estoque. */
    static final int LIMITE = 200;

    private final PerfilPrecoService perfilService;
    private final PrecoService precoService;
    private final FichaTecnicaRepository repository;

    public AlertaMargemResponse verificar(Long perfilId) {
        Long empresaId = perfilService.entidade(perfilId).getEmpresaId();
        LocalDate hoje = LocalDate.now();
        // uma ficha por produto: a maior versão vigente
        List<FichaTecnica> fichas = repository.findByEmpresaIdAndSituacao(empresaId, Situacao.ATIVO).stream()
                .filter(f -> f.vigenteEm(hoje))
                .collect(Collectors.toMap(FichaTecnica::getProdutoId, Function.identity(),
                        BinaryOperator.maxBy(Comparator.comparingInt(FichaTecnica::getVersao))))
                .values().stream()
                .sorted(Comparator.comparing(FichaTecnica::getId))
                .toList();
        List<AlertaMargemResponse.Item> itens = new ArrayList<>();
        int naoAvaliadas = 0;
        for (FichaTecnica ficha : fichas.stream().limit(LIMITE).toList()) {
            PrecoResponse preco;
            try {
                preco = precoService.calcular(ficha.getId(), perfilId);
            } catch (BusinessException e) {
                naoAvaliadas++;
                continue;
            }
            if (preco.margemAtualPercentual() == null) {
                naoAvaliadas++;
            } else if (preco.margemAtualPercentual().compareTo(preco.lucroAlvoPercentual()) < 0) {
                itens.add(new AlertaMargemResponse.Item(ficha.getId(), ficha.getDescricao(), preco.produtoId(),
                        preco.custoUnitario(), preco.precoAtual(), preco.precoSugerido(),
                        preco.margemAtualPercentual(), preco.lucroAlvoPercentual()));
            }
        }
        itens.sort(Comparator.comparing(AlertaMargemResponse.Item::margemAtualPercentual));
        return new AlertaMargemResponse(Math.min(fichas.size(), LIMITE) - naoAvaliadas, naoAvaliadas,
                fichas.size() > LIMITE, itens);
    }
}
