import { useEffect, useState } from 'react'
import { App, Button, Collapse, Flex, Input, Select, Skeleton, Switch, Typography } from 'antd'
import { mobileApi } from '@shared/api/httpClients'
import { ligarPush, pushLigado, pushSuportado } from './push'

const { Text } = Typography

interface Preferencia {
  desligadas: string[]
  silencioInicio: string | null
  silencioFim: string | null
  agruparMinutos: number
}

const TIPOS = [
  ['ESTOQUE', 'Estoque crítico'],
  ['FINANCEIRO', 'Contas e caixa'],
  ['FISCAL', 'Nota fiscal rejeitada'],
  ['SINCRONIZACAO', 'Sincronização do PDV'],
  ['OUTROS', 'Outros alertas'],
  ['RESUMO', 'Resumo do dia'],
] as const

const URL = '/api/v1/push/preferencias'

function Formulario() {
  const { message } = App.useApp()
  const [pref, setPref] = useState<Preferencia>()
  const [falhou, setFalhou] = useState(false)
  const [aparelho, setAparelho] = useState(false)
  const [salvando, setSalvando] = useState(false)

  useEffect(() => {
    mobileApi.get<Preferencia>(URL).then(
      (r) => setPref(r.data),
      () => setFalhou(true),
    )
    void pushLigado().then(setAparelho)
  }, [])

  if (falhou) return <Text type="danger">Não foi possível carregar as preferências.</Text>
  if (!pref) return <Skeleton active />

  const mudar = (parte: Partial<Preferencia>) => setPref({ ...pref, ...parte })
  const incompleto = !pref.silencioInicio !== !pref.silencioFim

  async function salvar() {
    setSalvando(true)
    try {
      await mobileApi.put(URL, pref)
      message.success('Preferências salvas')
    } catch {
      message.error('Não foi possível salvar')
    } finally {
      setSalvando(false)
    }
  }

  async function ligarAparelho(ligar: boolean) {
    const r = await ligarPush(ligar)
    setAparelho(r === 'ligado')
    if (r === 'negado') message.warning('O navegador bloqueou as notificações')
    if (r === 'indisponivel' || r === 'falhou') message.warning('Notificações indisponíveis neste momento')
  }

  return (
    <Flex vertical gap={10}>
      <Flex justify="space-between" align="center">
        <Text strong>Receber neste aparelho</Text>
        <Switch aria-label="Receber neste aparelho" checked={aparelho} disabled={!pushSuportado()} onChange={ligarAparelho} />
      </Flex>
      {TIPOS.map(([tipo, rotulo]) => (
        <Flex key={tipo} justify="space-between" align="center">
          <Text>{rotulo}</Text>
          <Switch
            aria-label={rotulo}
            checked={!pref.desligadas.includes(tipo)}
            onChange={(ligado) =>
              mudar({ desligadas: ligado ? pref.desligadas.filter((t) => t !== tipo) : [...pref.desligadas, tipo] })
            }
          />
        </Flex>
      ))}
      <Flex justify="space-between" align="center" gap={8}>
        <Text>Silêncio</Text>
        <Flex gap={6} align="center">
          <Input
            type="time"
            aria-label="Início do silêncio"
            value={pref.silencioInicio ?? ''}
            onChange={(e) => mudar({ silencioInicio: e.target.value || null })}
          />
          <Text>às</Text>
          <Input
            type="time"
            aria-label="Fim do silêncio"
            value={pref.silencioFim ?? ''}
            onChange={(e) => mudar({ silencioFim: e.target.value || null })}
          />
        </Flex>
      </Flex>
      <Flex justify="space-between" align="center" gap={8}>
        <Text>Agrupar avisos</Text>
        <Select
          style={{ width: 180 }}
          value={pref.agruparMinutos}
          onChange={(v) => mudar({ agruparMinutos: v })}
          options={[
            { value: 0, label: 'Na hora' },
            { value: 60, label: 'No máximo 1 por hora' },
            { value: 240, label: '1 a cada 4 horas' },
            { value: 1440, label: '1 por dia' },
          ]}
        />
      </Flex>
      {incompleto && <Text type="warning">Informe início e fim do silêncio.</Text>}
      <Button type="primary" block loading={salvando} disabled={incompleto} onClick={salvar}>
        Salvar
      </Button>
    </Flex>
  )
}

/** Tipos, horário de silêncio e agrupamento do push, por usuário e empresa. */
export default function PreferenciasNotificacao() {
  return <Collapse size="small" items={[{ key: 'notificacoes', label: 'Notificações', children: <Formulario /> }]} />
}
