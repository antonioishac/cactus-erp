package br.com.cactusdigital.erp.fiscal.repository;

import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.DfeManifestacao;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoRegistroManifestacao;
import br.com.cactusdigital.erp.fiscal.entity.TipoManifestacao;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DfeManifestacaoRepository extends JpaRepository<DfeManifestacao, Long> {

    Optional<DfeManifestacao> findByEmpresaIdAndAmbienteAndChaveAcessoAndTipoAndSituacao(Long empresaId, AmbienteFiscal ambiente,
            String chaveAcesso, TipoManifestacao tipo, SituacaoRegistroManifestacao situacao);

    List<DfeManifestacao> findByDocumentoIdOrderByIdDesc(Long documentoId);
}
