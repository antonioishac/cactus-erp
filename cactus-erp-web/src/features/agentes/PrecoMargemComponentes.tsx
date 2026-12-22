import { Space, Tag, Typography } from 'antd'
import { moeda } from '@shared/format/moeda'
import { COR_TIPO, ROTULO_TIPO, formatarMargem, formatarVariacao, variacaoPreco } from './precoMargem'
import type { PrecoSugestaoResponse } from './types'

const { Text } = Typography

export function TipoPrecoTag({ tipo }: { tipo: PrecoSugestaoResponse['tipo'] }) {
  return <Tag color={COR_TIPO[tipo]}>{ROTULO_TIPO[tipo]}</Tag>
}

export function PrecoDeParaCell({ s }: { s: PrecoSugestaoResponse }) {
  return (
    <div>
      <div>
        {moeda(s.precoAtual)} → <Text strong>{moeda(s.precoSugerido)}</Text>
      </div>
      <Text type="secondary">{formatarVariacao(variacaoPreco(s))}</Text>
    </div>
  )
}

export function MargemDeParaCell({ s }: { s: PrecoSugestaoResponse }) {
  return (
    <span>
      {formatarMargem(s.margemAtual)} → <Text strong>{formatarMargem(s.margemSugerida)}</Text>
    </span>
  )
}

/** Conteúdo da confirmação de Aceitar: mostra o impacto antes de alterar o cadastro (e o PDV). */
export function ImpactoAceite({ s }: { s: PrecoSugestaoResponse }) {
  return (
    <Space orientation="vertical" size={2} style={{ maxWidth: 320 }}>
      <Text strong>{s.produtoNome ?? `Produto ${s.produtoId}`}</Text>
      <Text>
        Preço: {moeda(s.precoAtual)} → {moeda(s.precoSugerido)} ({formatarVariacao(variacaoPreco(s))})
      </Text>
      <Text>
        Margem: {formatarMargem(s.margemAtual)} → {formatarMargem(s.margemSugerida)}
      </Text>
      <Text type="secondary">O preço é gravado no cadastro e segue para o PDV na próxima sincronização.</Text>
      {s.tipo === 'ESTOQUE_PARADO' && <Text type="warning">Promoção: o cadastro não guarda validade; voltar ao preço antigo é manual.</Text>}
    </Space>
  )
}
