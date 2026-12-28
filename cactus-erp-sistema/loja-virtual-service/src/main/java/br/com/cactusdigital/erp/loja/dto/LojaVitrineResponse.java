package br.com.cactusdigital.erp.loja.dto;

/** Dados públicos da loja para a vitrine — sem CNPJ, plano ou assinatura. */
public record LojaVitrineResponse(Long id, String nome, String subdominio, String emailContato, String telefone,
        String corPrimaria,
        /** muda a cada troca de logo (serve para furar cache); null sem logo */
        String logo,
        /** parcelas no cartão sem acréscimo, da configuração de pagamento da loja (1 = sem parcelamento sem juros) */
        int parcelasSemJuros,
        /** máximo de parcelas aceito no cartão */
        int parcelasMax,
        /** valor mínimo de cada parcela no cartão */
        java.math.BigDecimal parcelaMinima,
        /** false com "fechar agora" ou fora do horário; o checkout é recusado */
        boolean aberta,
        /** vazio = loja sem horário cadastrado */
        java.util.List<br.com.cactusdigital.erp.loja.entity.Turno> horarios,
        /** preenchido quando fechada pelo horário */
        java.time.LocalDateTime proximaAbertura,
        /** pedido mínimo, tempos estimados e taxas por bairro; nulos/lista vazia sem configuração */
        EntregaDto entrega,
        boolean retiradaAtiva,
        /** aceita dinheiro ou maquininha na entrega/retirada */
        boolean pagamentoNaEntrega) {
}
