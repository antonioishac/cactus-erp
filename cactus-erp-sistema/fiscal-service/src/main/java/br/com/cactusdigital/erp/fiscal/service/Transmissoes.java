package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import br.com.cactusdigital.erp.fiscal.entity.Transmissivel;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import java.time.Instant;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Orquestra "reservar (transação curta) → cadastro/SEFAZ/ACBr sem conexão presa → gravar o retorno (transação curta)".
 * {@code travar} sempre trava a linha, recarrega o documento e inicializa o que será usado fora da transação.
 */
@Component
class Transmissoes {

    private static final Set<SituacaoNotaFiscal> DEFINITIVAS = Set.of(SituacaoNotaFiscal.AUTORIZADA,
            SituacaoNotaFiscal.DENEGADA, SituacaoNotaFiscal.CANCELADA, SituacaoNotaFiscal.ENCERRADA);

    private final TransactionTemplate transacao;

    Transmissoes(PlatformTransactionManager transactionManager) {
        this.transacao = new TransactionTemplate(transactionManager);
    }

    static void exigirLivre(Transmissivel documento) {
        if (documento.emTransmissao()) {
            throw new ConflictException(FiscalErrorCode.DOCUMENTO_EM_TRANSMISSAO);
        }
    }

    /**
     * Emissão: o documento fica {@code ENVIADA} (em transmissão) até o retorno. {@code ENVIADA} com a reserva vencida é
     * retomada como {@code ERRO}: mesma data, número e chave, então uma autorização perdida volta como duplicidade.
     *
     * @param preparar consulta o que precisa e completa o documento (fora da transação); o resultado faz o envio e devolve
     *                 como gravar o retorno. {@code BusinessException} em qualquer das fases = nada foi enviado.
     */
    <E extends Transmissivel> E emitir(Supplier<E> travar, Set<SituacaoNotaFiscal> aceitas, Consumer<E> salvar,
                                       Function<E, Supplier<Consumer<E>>> preparar) {
        Reserva<E> reserva = emTransacao(() -> {
            E documento = travar.get();
            exigirLivre(documento);
            SituacaoNotaFiscal atual = documento.getSituacao();
            if (atual != SituacaoNotaFiscal.ENVIADA && !aceitas.contains(atual)) {
                throw new ConflictException(FiscalErrorCode.NOTA_FISCAL_SITUACAO_INVALIDA);
            }
            SituacaoNotaFiscal anterior = atual == SituacaoNotaFiscal.ENVIADA ? SituacaoNotaFiscal.ERRO : atual;
            String token = documento.reservarTransmissao();
            documento.setSituacao(SituacaoNotaFiscal.ENVIADA);
            return new Reserva<>(documento, anterior, documento.getDataEmissao(), token);
        });
        E documento = reserva.documento();
        Supplier<Consumer<E>> envio;
        try {
            if (reserva.anterior() != SituacaoNotaFiscal.ERRO || documento.getDataEmissao() == null) {
                documento.setDataEmissao(Instant.now());
            }
            envio = preparar.apply(documento);
            // Gravado antes do envio: após uma queda, a retomada remonta o mesmo documento.
            emTransacao(() -> {
                if (!reserva.token().equals(travar.get().getTransmissaoToken())) {
                    throw new ConflictException(FiscalErrorCode.DOCUMENTO_EM_TRANSMISSAO);
                }
                salvar.accept(documento);
                return null;
            });
        } catch (RuntimeException ex) {
            desfazer(travar, reserva);
            throw ex;
        }
        Consumer<E> retorno;
        try {
            retorno = envio.get();
        } catch (BusinessException ex) {
            desfazer(travar, reserva);
            throw ex;
        } catch (RuntimeException ex) {
            // Não se sabe se chegou ao destino.
            gravar(travar, reserva.token(), atual -> atual.setSituacao(SituacaoNotaFiscal.ERRO));
            throw ex;
        }
        return gravar(travar, reserva.token(), retorno);
    }

    /**
     * Evento sobre documento autorizado (cancelamento, encerramento, carta de correção): a situação não muda enquanto a
     * SEFAZ não confirmar; a reserva impede um segundo envio.
     */
    <E extends Transmissivel> E evento(Supplier<E> travar, Consumer<E> validar, Function<E, Consumer<E>> enviar) {
        Reserva<E> reserva = emTransacao(() -> {
            E documento = travar.get();
            exigirLivre(documento);
            validar.accept(documento);
            return new Reserva<>(documento, documento.getSituacao(), documento.getDataEmissao(), documento.reservarTransmissao());
        });
        Consumer<E> retorno;
        try {
            retorno = enviar.apply(reserva.documento());
        } catch (RuntimeException ex) {
            emTransacao(() -> {
                E atual = travar.get();
                if (reserva.token().equals(atual.getTransmissaoToken())) {
                    atual.liberarTransmissao();
                }
                return null;
            });
            throw ex;
        }
        return emTransacao(() -> {
            E atual = travar.get();
            if (atual.getSituacao() == SituacaoNotaFiscal.AUTORIZADA) {
                retorno.accept(atual);
            }
            atual.liberarTransmissao();
            return atual;
        });
    }

    /** Uma situação definitiva já gravada (por uma retomada) nunca é sobrescrita. */
    private <E extends Transmissivel> E gravar(Supplier<E> travar, String token, Consumer<E> retorno) {
        return emTransacao(() -> {
            E atual = travar.get();
            if (!DEFINITIVAS.contains(atual.getSituacao())) {
                retorno.accept(atual);
                atual.liberarTransmissao();
            }
            return atual;
        });
    }

    private <E extends Transmissivel> void desfazer(Supplier<E> travar, Reserva<E> reserva) {
        emTransacao(() -> {
            E atual = travar.get();
            if (reserva.token().equals(atual.getTransmissaoToken())) {
                atual.setSituacao(reserva.anterior());
                atual.setDataEmissao(reserva.dataEmissao());
                atual.liberarTransmissao();
            }
            return null;
        });
    }

    private <T> T emTransacao(Supplier<T> acao) {
        return transacao.execute(status -> acao.get());
    }

    private record Reserva<E>(E documento, SituacaoNotaFiscal anterior, Instant dataEmissao, String token) {
    }
}
