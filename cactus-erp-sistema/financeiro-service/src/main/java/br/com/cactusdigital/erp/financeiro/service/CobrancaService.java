package br.com.cactusdigital.erp.financeiro.service;

import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.financeiro.dto.CobrancaDtos.ItemFila;
import br.com.cactusdigital.erp.financeiro.dto.CobrancaDtos.RegistroRequest;
import br.com.cactusdigital.erp.financeiro.dto.CobrancaDtos.RegistroResponse;
import br.com.cactusdigital.erp.financeiro.dto.TituloEmAbertoResponse;
import br.com.cactusdigital.erp.financeiro.entity.ContaReceber;
import br.com.cactusdigital.erp.financeiro.entity.RegistroCobranca;
import br.com.cactusdigital.erp.financeiro.repository.ContaReceberRepository;
import br.com.cactusdigital.erp.financeiro.repository.RegistroCobrancaRepository;
import br.com.cactusdigital.erp.financeiro.dto.TipoTituloRelatorio;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Régua de cobrança interna: não envia nada, só diz quem cobrar e guarda o que foi feito.
 * Etapas fixas por dias de atraso: 1, 8, 16 e 31.
 */
@Service
@RequiredArgsConstructor
public class CobrancaService {

    private final TitulosEmAbertoService titulosService;
    private final ContaReceberRepository contaReceberRepository;
    private final RegistroCobrancaRepository repository;

    @Transactional(readOnly = true)
    public List<ItemFila> fila(Long empresaId, LocalDate hoje) {
        List<TituloEmAbertoResponse> vencidos = titulosService
                .listar(TipoTituloRelatorio.RECEBER, empresaId, null, hoje.minusDays(1), null);
        if (vencidos.isEmpty()) {
            return List.of();
        }
        Map<Long, RegistroCobranca> ultimos = repository
                .findByEmpresaIdAndContaReceberIdInOrderByDataContatoDescIdDesc(
                        empresaId, vencidos.stream().map(TituloEmAbertoResponse::tituloId).toList())
                .stream()
                .collect(Collectors.toMap(RegistroCobranca::getContaReceberId, Function.identity(), (maisRecente, antigo) -> maisRecente));

        return vencidos.stream().map(titulo -> {
            int dias = (int) java.time.temporal.ChronoUnit.DAYS.between(titulo.dataVencimento(), hoje);
            int inicio = inicioDaEtapa(dias);
            RegistroCobranca ultimo = ultimos.get(titulo.tituloId());
            LocalDate promessa = ultimo == null ? null : ultimo.getPromessaPara();
            boolean pendente = ultimo == null
                    || (promessa != null ? promessa.isBefore(hoje)
                            : ultimo.getDataContato().isBefore(titulo.dataVencimento().plusDays(inicio)));
            return new ItemFila(titulo.tituloId(), titulo.pessoaId(), titulo.numeroDocumento(), titulo.dataVencimento(),
                    dias, titulo.valorAtualizado(), etapa(inicio),
                    ultimo == null ? null : ultimo.getDataContato(), promessa, pendente);
        }).toList();
    }

    static int inicioDaEtapa(int diasAtraso) {
        return diasAtraso >= 31 ? 31 : diasAtraso >= 16 ? 16 : diasAtraso >= 8 ? 8 : 1;
    }

    private static String etapa(int inicio) {
        return switch (inicio) {
            case 31 -> "NEGOCIACAO";
            case 16 -> "NOTIFICACAO";
            case 8 -> "SEGUNDO_AVISO";
            default -> "LEMBRETE";
        };
    }

    @Transactional(readOnly = true)
    public List<RegistroResponse> historico(Long contaReceberId) {
        titulo(contaReceberId);
        return repository.findByContaReceberIdOrderByDataContatoDescIdDesc(contaReceberId).stream()
                .map(CobrancaService::resposta).toList();
    }

    @Transactional
    public RegistroResponse registrar(Long contaReceberId, RegistroRequest request) {
        ContaReceber conta = titulo(contaReceberId);
        return resposta(repository.save(RegistroCobranca.builder()
                .empresaId(conta.getEmpresaId())
                .contaReceberId(conta.getId())
                .dataContato(LocalDate.now())
                .canal(request.canal())
                .observacao(request.observacao().trim())
                .promessaPara(request.promessaPara())
                .build()));
    }

    /** O filtro de empresa vale também na busca por id: título de outra empresa não é encontrado. */
    private ContaReceber titulo(Long id) {
        return contaReceberRepository.findById(id).orElseThrow(() -> NotFoundException.of("Conta a receber", id));
    }

    private static RegistroResponse resposta(RegistroCobranca r) {
        return new RegistroResponse(r.getId(), r.getDataContato(), r.getCanal(), r.getObservacao(),
                r.getPromessaPara(), r.getCriadoPor());
    }
}
