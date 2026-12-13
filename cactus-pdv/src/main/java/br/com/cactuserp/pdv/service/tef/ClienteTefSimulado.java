package br.com.cactuserp.pdv.service.tef;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Cliente TEF SIMULADO, determinístico — para desenvolvimento, homologação interna e testes. NÃO é um TEF:
 * não fala com adquirente nenhuma, o estado vive em memória (reiniciar o processo zera o "host"). Só é usado se
 * {@code cactus.pdv.tef.modo=simulado}.
 *
 * <p>Cenários disparados pelos CENTAVOS do valor (para exercitar a tela sem mexer em código):
 * <ul>
 *   <li>.01 negada (51 - saldo insuficiente)</li>
 *   <li>.02 timeout COM o host tendo aprovado (pior caso: resposta perdida)</li>
 *   <li>.03 erro de comunicação sem registro no host</li>
 *   <li>.04 aprovada, mas o cancelamento posterior é recusado</li>
 *   <li>.05 aprovada, mas a primeira confirmação (CNF) falha</li>
 *   <li>demais: aprovada</li>
 * </ul>
 * Chaves para testes: {@link #hostIndisponivel}, {@link #falhasDeDesfazimento}, {@link #falhasDeConfirmacao}.
 */
public class ClienteTefSimulado implements ClienteTef {

    enum EstadoHost { APROVADA, CONFIRMADA, DESFEITA, CANCELADA }

    private static class RegistroHost {
        RespostaTef resposta;
        EstadoHost estado;
        BigDecimal valor;
    }

    private final Map<String, RegistroHost> host = new ConcurrentHashMap<>();
    private final AtomicLong sequenciaNsu = new AtomicLong(100000);
    private final AtomicInteger chamadasEfetuar = new AtomicInteger();

    /** Simula host fora do ar para consulta/CNF/NCN/CNC. */
    public volatile boolean hostIndisponivel;
    public final AtomicInteger falhasDeDesfazimento = new AtomicInteger();
    public final AtomicInteger falhasDeConfirmacao = new AtomicInteger();

    @Override
    public String nome() {
        return "SIMULADO";
    }

    public int chamadasEfetuar() {
        return chamadasEfetuar.get();
    }

    public EstadoHost estadoNoHost(String referencia) {
        RegistroHost r = host.get(referencia);
        return r == null ? null : r.estado;
    }

    @Override
    public synchronized RespostaTef efetuar(Solicitacao s) {
        chamadasEfetuar.incrementAndGet();
        RegistroHost existente = host.get(s.referencia());
        if (existente != null) { // idempotência: mesma referência, mesma resposta, sem nova captura
            return existente.resposta;
        }
        int centavos = s.valor().movePointRight(2).remainder(BigDecimal.valueOf(100)).intValue();
        if (hostIndisponivel) {
            return RespostaTef.erro("Simulado: host indisponível");
        }
        switch (centavos) {
            case 1:
                return RespostaTef.negada("51", "Transação negada - saldo/limite insuficiente");
            case 3:
                return RespostaTef.erro("Simulado: falha de comunicação com o PIN pad");
            default:
                break;
        }
        long n = sequenciaNsu.incrementAndGet();
        String bandeira = switch (s.tipo()) {
            case PIX -> "PIX";
            case DEBITO -> "MAESTRO";
            case CREDITO -> "VISA";
        };
        RespostaTef aprovada = new RespostaTef(RespostaTef.Resultado.APROVADA, String.valueOf(n), "H" + n,
                String.format("%06d", n % 1000000), bandeira, "SIMULADA", "00", "Transação aprovada (SIMULADA)",
                comprovante("VIA ESTABELECIMENTO", s, n, bandeira), comprovante("VIA CLIENTE", s, n, bandeira));
        RegistroHost r = new RegistroHost();
        r.resposta = aprovada;
        r.estado = EstadoHost.APROVADA;
        r.valor = s.valor();
        host.put(s.referencia(), r);
        if (centavos == 2) {
            return RespostaTef.timeout("Simulado: tempo esgotado aguardando resposta do host");
        }
        return aprovada;
    }

    private static String comprovante(String via, Solicitacao s, long nsu, String bandeira) {
        return "*** TRANSACAO SIMULADA - SEM VALOR ***\n" + via + "\n" + s.tipo() + " " + bandeira + "\n"
                + "VALOR: R$ " + s.valor().setScale(2) + (s.parcelas() > 1 ? "  (" + s.parcelas() + "x)" : "") + "\n"
                + "NSU: " + nsu + "\nREF: " + s.referencia();
    }

    @Override
    public synchronized boolean confirmar(Referencia ref) {
        if (hostIndisponivel) {
            return false;
        }
        RegistroHost r = host.get(ref.referencia());
        if (r == null || r.estado == EstadoHost.DESFEITA) {
            return false;
        }
        if (r.estado != EstadoHost.APROVADA) {
            return true; // já confirmada (idempotente)
        }
        if (falhasDeConfirmacao.getAndUpdate(v -> v > 0 ? v - 1 : 0) > 0) {
            return false;
        }
        if (r.valor.movePointRight(2).remainder(BigDecimal.valueOf(100)).intValue() == 5 && !jaFalhouCnf.contains(ref.referencia())) {
            jaFalhouCnf.add(ref.referencia());
            return false;
        }
        r.estado = EstadoHost.CONFIRMADA;
        return true;
    }

    private final java.util.Set<String> jaFalhouCnf = ConcurrentHashMap.newKeySet();

    @Override
    public synchronized boolean desfazer(Referencia ref) {
        if (hostIndisponivel) {
            return false;
        }
        RegistroHost r = host.get(ref.referencia());
        if (r == null) {
            return true; // nada a desfazer no host
        }
        if (r.estado == EstadoHost.DESFEITA) {
            return true;
        }
        if (r.estado != EstadoHost.APROVADA) {
            return false; // confirmada não se desfaz: só cancela
        }
        if (falhasDeDesfazimento.getAndUpdate(v -> v > 0 ? v - 1 : 0) > 0) {
            return false;
        }
        r.estado = EstadoHost.DESFEITA;
        return true;
    }

    @Override
    public synchronized RespostaTef cancelar(Referencia ref) {
        if (hostIndisponivel) {
            return RespostaTef.erro("Simulado: host indisponível");
        }
        RegistroHost r = host.get(ref.referencia());
        if (r == null || r.estado == EstadoHost.DESFEITA) {
            return RespostaTef.negada("99", "Transação original não encontrada");
        }
        int centavos = r.valor.movePointRight(2).remainder(BigDecimal.valueOf(100)).intValue();
        if (centavos == 4) {
            return RespostaTef.negada("57", "Cancelamento recusado pela adquirente (fora do prazo)");
        }
        if (r.estado == EstadoHost.APROVADA) {
            return RespostaTef.negada("98", "Transação ainda não confirmada");
        }
        long n = sequenciaNsu.incrementAndGet();
        r.estado = EstadoHost.CANCELADA;
        String texto = "*** CANCELAMENTO SIMULADO - SEM VALOR ***\nNSU ORIGINAL: " + r.resposta.nsu()
                + "\nVALOR: R$ " + r.valor.setScale(2) + "\nNSU CANCELAMENTO: " + n;
        return new RespostaTef(RespostaTef.Resultado.APROVADA, String.valueOf(n), "H" + n, null, r.resposta.bandeira(),
                r.resposta.rede(), "00", "Cancelamento aprovado (SIMULADO)", texto, texto);
    }

    @Override
    public Optional<RespostaTef> consultar(String referencia) throws TefIndisponivelException {
        if (hostIndisponivel) {
            throw new TefIndisponivelException("Simulado: host indisponível");
        }
        RegistroHost r = host.get(referencia);
        return r == null ? Optional.empty() : Optional.of(r.resposta);
    }
}
