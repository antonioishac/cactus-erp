package br.com.cactusdigital.erp.mobile.coletor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Leituras nos serviços donos dos dados (mesmos endpoints que o ERP web usa em {@code useAlertas.ts}). */
public interface FontesErp {

    List<Nota> notasRejeitadas(Long empresaId);

    /** Contas a pagar em aberto com vencimento até a data. */
    List<Titulo> pagarAte(Long empresaId, LocalDate data);

    List<Reposicao> reposicao(Long empresaId);

    /** Até 50 registros do PDV no status ({@code ERRO} ou {@code RECEBIDO}), só da loja da empresa. */
    List<RegistroPdv> registrosPdv(Long empresaId, String status, String ordem);

    /** Saldo por lote e depósito vencido ou a vencer em até {@code dias} (até 500 linhas, validade mais próxima primeiro). */
    List<Lote> lotesVencendo(Long empresaId, int dias);

    /** Quantidade de vendas do dia segundo a última carga do BI. */
    int vendasNoDia(Long empresaId, LocalDate dia);

    /** Saldos abaixo de zero (divergência entre o sistema e o físico). */
    int saldosNegativos(Long empresaId);

    /** Perfis de preço da empresa (producao-service). */
    List<Perfil> perfisPreco(Long empresaId);

    /** Fichas com lucro abaixo do alvo do perfil, ao custo do momento. */
    AlertaMargem margens(Long perfilId);

    record Lote(Long loteId, String codigo, String produtoNome, Long depositoId, String depositoNome,
            LocalDate dataValidade, long diasParaVencer) {}

    record Perfil(Long id, String nome, String situacao) {}

    record AlertaMargem(int avaliadas, int naoAvaliadas, List<Margem> itens) {}

    record Margem(Long fichaId, String descricao) {}

    record Nota(Long id, Long numero, Long vendaId, String mensagemSefaz, String dataEmissao) {}

    record Titulo(Long tituloId, String descricao, String numeroDocumento, LocalDate dataVencimento, BigDecimal valorSaldo) {}

    record RegistroPdv(Long id, String tipoRegistro, String dispositivoId, String motivoErro, Instant dataCriacao) {}

    record Reposicao(Long produtoId, String produtoNome, String urgencia, BigDecimal diasCobertura) {}
}
