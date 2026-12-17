package br.com.cactuserp.pdv.entity;

import lombok.Getter;
import lombok.Setter;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "DISPOSITIVO_CAIXA")
@Getter
@Setter
public class DispositivoCaixa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "ID_PDV_CAIXA", nullable = false)
    private PdvCaixa caixa;

    @Column(name = "HOSTNAME", length = 100, nullable = false, unique = true)
    private String hostname;

    @Column(name = "MAC_ADDRESS", length = 50)
    private String macAddress;

    @Column(name = "SO_NOME", length = 50)
    private String soNome;

    @Column(name = "DATA_VINCULO", nullable = false)
    private LocalDateTime dataVinculo;

    @Column(name = "ULTIMO_LOGIN")
    private LocalDateTime ultimoLogin;

    @Column(name = "ATIVO", length = 1, nullable = false)
    private String ativo = "S";

    public DispositivoCaixa() {}

    public void setHostname(String h) { this.hostname = h; }
    public void setMacAddress(String m) { this.macAddress = m; }
    public void setSoNome(String s) { this.soNome = s; }
    public void setDataVinculo(LocalDateTime d) { this.dataVinculo = d; }
    public void setUltimoLogin(LocalDateTime u) { this.ultimoLogin = u; }
    public void setAtivo(String a) { this.ativo = a; }

    public boolean isAtivo() { return "S".equals(ativo); }
}
