/** Inventário filtrado por endereço: o ajuste é do saldo do depósito, então a contagem é do total. */
export const AVISO_CONTAGEM_TOTAL =
  'Conte o TOTAL do produto no depósito, não só o que está na rua filtrada.'

export const AVISO_CONTAGEM_DETALHE =
  'Contar só parte dá baixa indevida no estoque. Some também os outros endereços indicados e o que estiver fora de endereço.'

export const textoOutrosEnderecos = (enderecos?: string[]) =>
  enderecos?.length ? `Também está em: ${enderecos.join(', ')}` : null
