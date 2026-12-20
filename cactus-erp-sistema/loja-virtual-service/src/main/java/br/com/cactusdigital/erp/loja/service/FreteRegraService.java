package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.LojaAdminDto.FreteRegraRequest;
import br.com.cactusdigital.erp.loja.dto.LojaAdminDto.FreteRegraResponse;
import br.com.cactusdigital.erp.loja.entity.FreteRegraLoja;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.frete.ProvedorFrete.OpcaoFrete;
import br.com.cactusdigital.erp.loja.repository.FreteRegraLojaRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Tabela de frete própria da loja: CRUD e as opções que ela gera para um carrinho. */
@Service
@RequiredArgsConstructor
public class FreteRegraService {

    public static final String PREFIXO_SERVICO = "TABELA_";

    private final FreteRegraLojaRepository repository;
    private final LojaService lojaService;
    private final EscopoLoja escopo;

    @Transactional(readOnly = true)
    public List<FreteRegraResponse> listar(Long lojaId) {
        escopo.exigir(lojaId);
        return repository.findByLojaIdOrderByCepInicioAscIdAsc(lojaId).stream().map(FreteRegraService::dto).toList();
    }

    @Transactional
    public FreteRegraResponse criar(FreteRegraRequest r) {
        escopo.exigir(r.lojaId());
        lojaService.buscarEntidade(r.lojaId());
        FreteRegraLoja f = FreteRegraLoja.builder().lojaId(r.lojaId()).build();
        aplicar(f, r);
        return dto(repository.save(f));
    }

    @Transactional
    public FreteRegraResponse atualizar(Long id, FreteRegraRequest r) {
        FreteRegraLoja f = buscar(id);
        aplicar(f, r);
        return dto(f);
    }

    @Transactional
    public void excluir(Long id) {
        repository.delete(buscar(id));
    }

    /** Opções das regras ativas que cobrem o CEP e o peso. Frete grátis da regra zera o valor. */
    @Transactional(readOnly = true)
    public List<OpcaoFrete> opcoes(Long lojaId, String cep, BigDecimal peso, BigDecimal valorCarrinho) {
        return repository.findByLojaIdAndSituacao(lojaId, Situacao.ATIVO).stream()
                .filter(f -> f.getCepInicio().compareTo(cep) <= 0 && f.getCepFim().compareTo(cep) >= 0)
                .filter(f -> f.getPesoMaxKg() == null || peso.compareTo(f.getPesoMaxKg()) <= 0)
                .map(f -> {
                    boolean gratis = f.getGratisAcima() != null && valorCarrinho.compareTo(f.getGratisAcima()) >= 0;
                    BigDecimal valor = gratis ? BigDecimal.ZERO
                            : f.getValorBase().add(f.getValorPorKg().multiply(peso)).setScale(2, RoundingMode.HALF_UP);
                    return new OpcaoFrete(PREFIXO_SERVICO + f.getId(), gratis ? f.getNome() + " (frete grátis)" : f.getNome(),
                            valor.setScale(2), f.getPrazoDias());
                }).toList();
    }

    private void aplicar(FreteRegraLoja f, FreteRegraRequest r) {
        if (r.cepInicio().compareTo(r.cepFim()) > 0) {
            throw new BusinessException(LojaVirtualErrorCode.FRETE_REGRA_INVALIDA);
        }
        f.setNome(r.nome().trim());
        f.setCepInicio(r.cepInicio());
        f.setCepFim(r.cepFim());
        f.setPesoMaxKg(r.pesoMaxKg());
        f.setValorBase(r.valorBase());
        f.setValorPorKg(r.valorPorKg() == null ? BigDecimal.ZERO : r.valorPorKg());
        f.setPrazoDias(r.prazoDias());
        f.setGratisAcima(r.gratisAcima());
        if (r.situacao() != null) {
            f.setSituacao(r.situacao());
        }
    }

    private FreteRegraLoja buscar(Long id) {
        FreteRegraLoja f = repository.findById(id).orElseThrow(() -> NotFoundException.of("Regra de frete", id));
        escopo.exigir(f.getLojaId());
        return f;
    }

    private static FreteRegraResponse dto(FreteRegraLoja f) {
        return new FreteRegraResponse(f.getId(), f.getLojaId(), f.getNome(), f.getCepInicio(), f.getCepFim(), f.getPesoMaxKg(),
                f.getValorBase(), f.getValorPorKg(), f.getPrazoDias(), f.getGratisAcima(), f.getSituacao());
    }
}
