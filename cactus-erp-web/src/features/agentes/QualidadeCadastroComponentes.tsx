import { Link } from 'react-router-dom'
import { Space, Tag, Typography } from 'antd'
import { COR_PROBLEMA, ROTULO_PROBLEMA, idsRelacionados, soAlerta } from './qualidadeCadastro'
import type { QualidadeSugestaoResponse } from './types'

const { Text } = Typography

export function ProblemaTag({ tipo }: { tipo: QualidadeSugestaoResponse['tipo'] }) {
  return <Tag color={COR_PROBLEMA[tipo]}>{ROTULO_PROBLEMA[tipo]}</Tag>
}

/** Valor atual → sugerido; sem valor sugerido mostra só o valor atual (alerta sem correção automática). */
export function DeParaCell({ s }: { s: QualidadeSugestaoResponse }) {
  if (s.tipo === 'DUPLICADO_PROVAVEL') {
    return (
      <span>
        Parecido com{' '}
        {idsRelacionados(s.relacionados).map((id, i) => (
          <span key={id}>
            {i > 0 && ', '}
            <Link to={`/cadastro-base/produtos/${id}`}>#{id}</Link>
          </span>
        ))}
      </span>
    )
  }
  return (
    <div>
      <Text delete={s.valorSugerido != null}>{s.valorAtual || '(vazio)'}</Text>
      {s.valorSugerido != null && (
        <div>
          → <Text strong>{s.valorSugerido}</Text> {s.origem === 'MODELO' && <Tag color="geekblue">Sugerido pelo modelo</Tag>}
        </div>
      )}
    </div>
  )
}

/** Conteúdo da confirmação de Aceitar: mostra o que será gravado no cadastro (e levado ao PDV). */
export function ImpactoCorrecao({ s }: { s: QualidadeSugestaoResponse }) {
  return (
    <Space orientation="vertical" size={2} style={{ maxWidth: 320 }}>
      <Text strong>{s.produtoNome ?? `Produto ${s.produtoId}`}</Text>
      <Text>
        {ROTULO_PROBLEMA[s.tipo]}: {s.valorAtual || '(vazio)'} → {s.valorSugerido}
      </Text>
      {s.origem === 'MODELO' && <Text type="warning">Sugerido pelo modelo a partir da descrição: confira antes de aceitar.</Text>}
      <Text type="secondary">A correção é gravada no cadastro e segue para o PDV na próxima sincronização.</Text>
      {soAlerta(s) && <Text type="danger">Este alerta não tem correção automática.</Text>}
    </Space>
  )
}
