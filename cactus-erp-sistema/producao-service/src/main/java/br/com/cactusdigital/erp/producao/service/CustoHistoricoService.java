package br.com.cactusdigital.erp.producao.service;

import br.com.cactusdigital.erp.producao.dto.CustoHistoricoResponse;
import br.com.cactusdigital.erp.producao.dto.CustoResponse;
import br.com.cactusdigital.erp.producao.entity.CustoHistorico;
import br.com.cactusdigital.erp.producao.repository.CustoHistoricoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CustoHistoricoService {

    private final CustoHistoricoRepository repository;
    private final CustoService custoService;
    private final FichaTecnicaService fichaService;

    @Transactional
    public CustoHistoricoResponse registrar(Long fichaId) {
        CustoResponse custo = custoService.calcular(fichaId, null);
        return converter(repository.save(CustoHistorico.builder()
                .empresaId(fichaService.entidade(fichaId).getEmpresaId())
                .fichaId(fichaId)
                .produtoId(custo.produtoId())
                .quantidade(custo.quantidade())
                .custoTotal(custo.custoTotal())
                .custoUnitario(custo.custoUnitario())
                .completo(custo.completo())
                .build()));
    }

    @Transactional(readOnly = true)
    public Page<CustoHistoricoResponse> listar(Long fichaId, Pageable pageable) {
        fichaService.entidade(fichaId);
        return repository.findByFichaId(fichaId, pageable).map(CustoHistoricoService::converter);
    }

    private static CustoHistoricoResponse converter(CustoHistorico h) {
        return new CustoHistoricoResponse(h.getId(), h.getDataCriacao(), h.getQuantidade(), h.getCustoTotal(),
                h.getCustoUnitario(), h.isCompleto(), h.getCriadoPor());
    }
}
