package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.loja.entity.BannerLoja;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BannerLojaRepository extends JpaRepository<BannerLoja, Long> {

    List<BannerLoja> findByLojaIdOrderByPosicaoAscOrdemAscIdAsc(Long lojaId);

    List<BannerLoja> findByLojaIdAndSituacaoOrderByPosicaoAscOrdemAscIdAsc(Long lojaId, Situacao situacao);
}
