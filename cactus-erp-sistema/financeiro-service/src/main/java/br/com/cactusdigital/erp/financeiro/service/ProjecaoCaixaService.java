package br.com.cactusdigital.erp.financeiro.service;

import br.com.cactusdigital.erp.financeiro.dto.ProjecaoCaixaResponse;
import br.com.cactusdigital.erp.financeiro.entity.ContaBancaria;
import br.com.cactusdigital.erp.financeiro.entity.ContaPagar;
import br.com.cactusdigital.erp.financeiro.entity.ContaReceber;
import br.com.cactusdigital.erp.financeiro.entity.SituacaoTitulo;
import br.com.cactusdigital.erp.financeiro.repository.ContaBancariaRepository;
import br.com.cactusdigital.erp.financeiro.repository.ContaPagarRepository;
import br.com.cactusdigital.erp.financeiro.repository.ContaReceberRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Parte do saldo atual das contas ativas e aplica os títulos em aberto por vencimento. Vencidos
 * a pagar entram hoje; vencidos a receber só entram se pedido (cenário prudente por padrão).
 */
@Service
@RequiredArgsConstructor
public class ProjecaoCaixaService {

    private static final List<SituacaoTitulo> EM_ABERTO = List.of(SituacaoTitulo.ABERTA, SituacaoTitulo.PARCIAL);
    private static final LocalDate VENCIMENTO_MINIMO = LocalDate.of(1000, 1, 1);

    private final ContaBancariaRepository contaBancariaRepository;
    private final ContaReceberRepository contaReceberRepository;
    private final ContaPagarRepository contaPagarRepository;

    @Transactional(readOnly = true)
    public ProjecaoCaixaResponse projetar(Long empresaId, LocalDate hoje, int dias, boolean incluirVencidosReceber) {
        LocalDate fim = hoje.plusDays(Math.clamp(dias, 1, 365));
        BigDecimal saldoAtual = contaBancariaRepository.findByEmpresaIdAndAtivoTrue(empresaId).stream()
                .map(ContaBancaria::getSaldoAtual).reduce(BigDecimal.ZERO, BigDecimal::add);

        // [entradas, saídas] por dia
        Map<LocalDate, BigDecimal[]> movimentos = new TreeMap<>();
        movimentos.put(hoje, zerado());
        BigDecimal vencidoAReceber = BigDecimal.ZERO;
        BigDecimal vencidoAPagar = BigDecimal.ZERO;

        for (ContaReceber conta : contaReceberRepository
                .findByEmpresaIdAndDataVencimentoBetweenAndSituacaoIn(empresaId, VENCIMENTO_MINIMO, fim, EM_ABERTO)) {
            boolean vencido = conta.getDataVencimento().isBefore(hoje);
            if (vencido) {
                vencidoAReceber = vencidoAReceber.add(conta.getValorSaldo());
                if (!incluirVencidosReceber) {
                    continue;
                }
            }
            somar(movimentos, vencido ? hoje : conta.getDataVencimento(), 0, conta.getValorSaldo());
        }
        for (ContaPagar conta : contaPagarRepository
                .findByEmpresaIdAndDataVencimentoBetweenAndSituacaoIn(empresaId, VENCIMENTO_MINIMO, fim, EM_ABERTO)) {
            boolean vencido = conta.getDataVencimento().isBefore(hoje);
            if (vencido) {
                vencidoAPagar = vencidoAPagar.add(conta.getValorSaldo());
            }
            somar(movimentos, vencido ? hoje : conta.getDataVencimento(), 1, conta.getValorSaldo());
        }

        BigDecimal saldo = saldoAtual;
        BigDecimal menor = null;
        LocalDate dataMenor = null;
        LocalDate primeiraNegativa = null;
        List<ProjecaoCaixaResponse.Dia> linhas = new ArrayList<>(movimentos.size());
        for (var dia : movimentos.entrySet()) {
            BigDecimal[] valores = dia.getValue();
            saldo = saldo.add(valores[0]).subtract(valores[1]);
            linhas.add(new ProjecaoCaixaResponse.Dia(dia.getKey(), valores[0], valores[1], saldo));
            if (menor == null || saldo.compareTo(menor) < 0) {
                menor = saldo;
                dataMenor = dia.getKey();
            }
            if (primeiraNegativa == null && saldo.signum() < 0) {
                primeiraNegativa = dia.getKey();
            }
        }
        return new ProjecaoCaixaResponse(saldoAtual, vencidoAReceber, vencidoAPagar, saldo, menor, dataMenor,
                primeiraNegativa, linhas);
    }

    private static BigDecimal[] zerado() {
        return new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO};
    }

    private static void somar(Map<LocalDate, BigDecimal[]> movimentos, LocalDate data, int indice, BigDecimal valor) {
        BigDecimal[] valores = movimentos.computeIfAbsent(data, d -> zerado());
        valores[indice] = valores[indice].add(valor);
    }
}
