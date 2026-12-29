package br.com.cactusdigital.erp.mobile.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.mobile.config.EscopoUsuario;
import br.com.cactusdigital.erp.mobile.dto.*;
import br.com.cactusdigital.erp.mobile.entity.Tarefa;
import br.com.cactusdigital.erp.mobile.entity.TarefaFoto;
import br.com.cactusdigital.erp.mobile.exception.MobileErrorCode;
import br.com.cactusdigital.erp.mobile.repository.TarefaFotoRepository;
import br.com.cactusdigital.erp.mobile.repository.TarefaRepository;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Sempre na empresa do token; quem não gerencia estoque só alcança as próprias tarefas e as sem responsável. */
@Service
public class TarefaService {

    private final TarefaRepository tarefas;
    private final TarefaFotoRepository fotos;
    private final EscopoUsuario escopo;

    private final AlertaPushNotificador push;

    public TarefaService(TarefaRepository tarefas, TarefaFotoRepository fotos, EscopoUsuario escopo,
            AlertaPushNotificador push) {
        this.push = push;
        this.tarefas = tarefas;
        this.fotos = fotos;
        this.escopo = escopo;
    }

    @Transactional(readOnly = true)
    public Page<TarefaResponse> listar(Tarefa.Status status, Pageable pageable) {
        Long filtro = gerente() ? null : escopo.usuarioId();
        return tarefas.buscar(escopo.empresaId(), status, filtro, pageable).map(TarefaService::resposta);
    }

    @Transactional
    public TarefaResponse criar(TarefaRequest r) {
        String codigos = r.codigos() == null || r.codigos().isEmpty() ? null
                : String.join(",", r.codigos().stream().map(String::trim).toList());
        Tarefa nova = tarefas.save(Tarefa.builder()
                .empresaId(escopo.empresaId()).tipo(r.tipo()).status(Tarefa.Status.PENDENTE)
                .titulo(r.titulo().trim()).instrucao(r.instrucao()).codigos(codigos)
                .responsavelId(r.responsavelId()).responsavelNome(r.responsavelNome()).prazo(r.prazo())
                .build());
        avisarResponsavel(nova);
        return resposta(nova);
    }

    @Transactional
    public TarefaResponse atribuir(Long id, AtribuirTarefaRequest r) {
        Tarefa t = pendente(id);
        boolean mudou = !java.util.Objects.equals(t.getResponsavelId(), r.responsavelId());
        t.setResponsavelId(r.responsavelId());
        t.setResponsavelNome(r.responsavelId() == null ? null : r.responsavelNome());
        if (mudou) {
            avisarResponsavel(t);
        }
        return resposta(t);
    }

    @Transactional
    public TarefaResponse cancelar(Long id) {
        Tarefa t = pendente(id);
        t.setStatus(Tarefa.Status.CANCELADA);
        return resposta(t);
    }

    @Transactional
    public TarefaResponse concluir(Long id, ConcluirTarefaRequest r) {
        Tarefa t = alcancavel(id);
        String lido = r.codigoLido() == null ? null : r.codigoLido().trim();
        if (repetida(t, lido, r)) {
            return resposta(t);
        }
        exigirPendente(t);
        if (t.getCodigos() != null && (lido == null || !Arrays.asList(t.getCodigos().split(",")).contains(lido))) {
            throw new BusinessException(MobileErrorCode.TAREFA_CODIGO_DIVERGENTE);
        }
        if (t.getTipo() == Tarefa.Tipo.CONTAR && r.quantidade() == null) {
            throw new BusinessException(MobileErrorCode.TAREFA_QUANTIDADE_OBRIGATORIA);
        }
        if (r.fotoBase64() != null && !r.fotoBase64().isBlank()) {
            fotos.save(new TarefaFoto(t.getId(), jpeg(r.fotoBase64())));
            t.setTemFoto(true);
        }
        t.setStatus(Tarefa.Status.CONCLUIDA);
        t.setCodigoLido(lido);
        t.setQuantidade(r.quantidade());
        t.setObservacao(r.observacao());
        t.setConcluidaEm(Instant.now());
        t.setConcluidaPor(escopo.usuarioId());
        return resposta(t);
    }

    @Transactional(readOnly = true)
    public byte[] foto(Long id) {
        Tarefa t = alcancavel(id);
        return fotos.findById(t.getId()).orElseThrow(() -> new BusinessException(MobileErrorCode.TAREFA_NAO_ENCONTRADA))
                .getConteudo();
    }

    /** Só depois do commit; quem atribui a si mesmo não precisa de aviso. */
    private void avisarResponsavel(Tarefa t) {
        Long responsavel = t.getResponsavelId();
        if (responsavel == null || responsavel.equals(escopo.usuarioId())) {
            return;
        }
        Long empresaId = t.getEmpresaId();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                push.avisarTarefa(empresaId, responsavel);
            }
        });
    }

    private Tarefa pendente(Long id) {
        Tarefa t = alcancavel(id);
        exigirPendente(t);
        return t;
    }

    private static void exigirPendente(Tarefa t) {
        if (t.getStatus() != Tarefa.Status.PENDENTE) {
            throw new BusinessException(MobileErrorCode.TAREFA_ENCERRADA);
        }
    }

    /** Reenvio da fila offline cuja resposta se perdeu: mesma conclusão, do mesmo usuário. */
    private boolean repetida(Tarefa t, String lido, ConcluirTarefaRequest r) {
        boolean mesmaQuantidade = t.getQuantidade() == null ? r.quantidade() == null
                : r.quantidade() != null && t.getQuantidade().compareTo(r.quantidade()) == 0;
        return t.getStatus() == Tarefa.Status.CONCLUIDA && mesmaQuantidade
                && java.util.Objects.equals(t.getConcluidaPor(), escopo.usuarioId())
                && java.util.Objects.equals(t.getCodigoLido(), lido)
                && java.util.Objects.equals(t.getObservacao(), r.observacao());
    }

    private Tarefa alcancavel(Long id) {
        Tarefa t = tarefas.findByIdAndEmpresaId(id, escopo.empresaId())
                .orElseThrow(() -> new BusinessException(MobileErrorCode.TAREFA_NAO_ENCONTRADA));
        if (!gerente() && t.getResponsavelId() != null && !t.getResponsavelId().equals(escopo.usuarioId())) {
            throw new BusinessException(MobileErrorCode.TAREFA_NAO_ENCONTRADA);
        }
        return t;
    }

    private static boolean gerente() {
        return SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .anyMatch(a -> "ESTOQUE_GERENCIAR".equals(a.getAuthority()));
    }

    /** Só JPEG (o celular recomprime antes de enviar); aceita data URL. */
    private static byte[] jpeg(String base64) {
        try {
            byte[] bytes = Base64.getDecoder().decode(base64.substring(base64.indexOf(',') + 1));
            if (bytes.length > 3 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8) {
                return bytes;
            }
        } catch (IllegalArgumentException e) {
            // cai no erro de negócio abaixo
        }
        throw new BusinessException(MobileErrorCode.TAREFA_FOTO_INVALIDA);
    }

    private static TarefaResponse resposta(Tarefa t) {
        return new TarefaResponse(t.getId(), t.getTipo(), t.getStatus(), t.getTitulo(), t.getInstrucao(), t.getCodigos() != null,
                t.getResponsavelId(), t.getResponsavelNome(), t.getPrazo(), t.getCodigoLido(), t.getQuantidade(),
                t.getObservacao(), t.getConcluidaEm(), t.isTemFoto());
    }
}
