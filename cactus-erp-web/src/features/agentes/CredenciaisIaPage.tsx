import { useState } from 'react'
import { Alert, App, Button, Card, Flex, Form, Input, Popconfirm, Select, Space, Switch, Tooltip, Typography } from 'antd'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { CredencialResumo } from './CredenciaisIaComponentes'
import { CustosIaCard } from './CustosIaCard'
import {
  MODELO_SUGERIDO,
  ROTULO_PROVEDOR,
  montarPedido,
  validarCredencial,
  type ErrosCredencial,
  type FormularioCredencial,
} from './credenciais'
import { useAtualizarCredencial, useCredenciais, useCriarCredencial, useRemoverCredencial, useTestarCredencial } from './credenciaisQueries'
import type { CredencialResponse, ProvedorIa } from './credenciaisTypes'
import { useAgenteEmpresa } from './queries'

const { Title, Paragraph } = Typography

function erroDe(e: unknown, padrao: string): string {
  return e instanceof Error ? e.message : padrao
}

function formularioInicial(c?: CredencialResponse): FormularioCredencial {
  return {
    provedor: c?.provedor ?? 'ANTHROPIC',
    urlBase: c?.urlBase ?? '',
    modelo: c?.modelo ?? MODELO_SUGERIDO.ANTHROPIC,
    chave: '',
    ativa: c?.ativa ?? true,
  }
}

export default function CredenciaisIaPage() {
  const { message } = App.useApp()
  const { authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'AGENTES_GERENCIAR')
  const { data, isLoading, error } = useCredenciais()
  const { data: empresa } = useAgenteEmpresa()
  const criar = useCriarCredencial()
  const atualizar = useAtualizarCredencial()
  const remover = useRemoverCredencial()
  const testar = useTestarCredencial()

  const atual = data?.credenciais[0]
  const [editando, setEditando] = useState(false)
  const [form, setForm] = useState<FormularioCredencial>(formularioInicial())
  const [erros, setErros] = useState<ErrosCredencial>({})

  const abrir = (c?: CredencialResponse) => {
    setForm(formularioInicial(c))
    setErros({})
    setEditando(true)
  }

  const salvar = async () => {
    const e = validarCredencial(form, !!atual)
    setErros(e)
    if (Object.keys(e).length > 0) return
    try {
      if (atual) await atualizar.mutateAsync({ id: atual.id, pedido: montarPedido(form) })
      else await criar.mutateAsync(montarPedido(form))
      message.success('Chave salva. Ela fica cifrada e não será exibida de novo.')
      setForm(formularioInicial())
      setEditando(false)
    } catch (err) {
      message.error(erroDe(err, 'Não foi possível salvar a chave.'))
    }
  }

  const aoTestar = async () => {
    if (!atual) return
    try {
      const r = await testar.mutateAsync(atual.id)
      if (r.ok) message.success(r.mensagem)
      else message.warning(r.mensagem)
    } catch (err) {
      message.error(erroDe(err, 'Falha ao testar a conexão.'))
    }
  }

  const aoRemover = async () => {
    if (!atual) return
    try {
      await remover.mutateAsync(atual.id)
      message.success('Chave removida. A empresa volta ao modelo padrão.')
    } catch (err) {
      message.error(erroDe(err, 'Falha ao remover.'))
    }
  }

  const semPermissao = !podeGerenciar ? 'Exige AGENTES_GERENCIAR.' : ''

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Chave própria de IA
      </Title>
      <Paragraph type="secondary" style={{ margin: 0 }}>
        Opcional: use a chave do seu provedor de IA em nuvem (o consumo é cobrado por ele). Sem chave própria, valem o modelo local ou o do ambiente. A chave fica
        cifrada, nunca é exibida de novo e só é usada com o perfil de modelo "Nuvem". Os dados enviados ao modelo são os mesmos já definidos para cada agente.
      </Paragraph>

      {error && <Alert type="error" showIcon title="Não foi possível carregar" description={erroDe(error, '')} />}
      {data && !data.byokHabilitado && (
        <Alert type="info" showIcon title="Chave própria indisponível neste ambiente" description="O administrador do servidor precisa habilitar o recurso (cactus.agentes.byok)." />
      )}

      {/* Com a consulta em erro não se sabe se há chave: não afirmar que não há. */}
      {!(error && !data) && (
        <Card loading={isLoading} title={atual ? 'Credencial cadastrada' : 'Nenhuma chave cadastrada'}>
          {atual && !editando && (
            <Flex vertical gap={16}>
              <CredencialResumo credencial={atual} tokensNoMes={empresa?.tokensNoMes ?? 0} limiteMensalTokens={empresa?.limiteMensalTokens ?? null} />
              <Space>
                <Tooltip title={semPermissao}>
                  <span>
                    <Button disabled={!podeGerenciar || !data?.byokHabilitado} onClick={() => abrir(atual)}>
                      Trocar chave / editar
                    </Button>
                  </span>
                </Tooltip>
                <Button disabled={!podeGerenciar || !data?.byokHabilitado} loading={testar.isPending} onClick={aoTestar}>
                  Testar conexão
                </Button>
                <Popconfirm title="Remover a chave própria?" description="A empresa volta ao modelo padrão." okText="Remover" cancelText="Voltar" onConfirm={aoRemover} disabled={!podeGerenciar}>
                  <Button danger disabled={!podeGerenciar} loading={remover.isPending}>
                    Remover
                  </Button>
                </Popconfirm>
              </Space>
            </Flex>
          )}

          {!atual && !editando && (
            <Tooltip title={semPermissao}>
              <span>
                <Button type="primary" disabled={!podeGerenciar || !data?.byokHabilitado} onClick={() => abrir()}>
                  Cadastrar chave
                </Button>
              </span>
            </Tooltip>
          )}

          {editando && (
            <Form layout="vertical" autoComplete="off" onFinish={salvar} style={{ maxWidth: 520 }}>
              <Form.Item label="Provedor">
                <Select
                  value={form.provedor}
                  options={(Object.keys(ROTULO_PROVEDOR) as ProvedorIa[]).map((p) => ({ value: p, label: ROTULO_PROVEDOR[p] }))}
                  onChange={(p: ProvedorIa) => setForm({ ...form, provedor: p, modelo: form.modelo || MODELO_SUGERIDO[p] })}
                />
              </Form.Item>
              {form.provedor === 'OPENAI_COMPATIVEL' && (
                <Form.Item label="URL base" validateStatus={erros.urlBase ? 'error' : undefined} help={erros.urlBase ?? 'Ex.: https://api.openai.com/v1 (https público; o servidor pode restringir os hosts).'}>
                  <Input value={form.urlBase} onChange={(e) => setForm({ ...form, urlBase: e.target.value })} />
                </Form.Item>
              )}
              <Form.Item label="Modelo" validateStatus={erros.modelo ? 'error' : undefined} help={erros.modelo}>
                <Input value={form.modelo} onChange={(e) => setForm({ ...form, modelo: e.target.value })} />
              </Form.Item>
              <Form.Item
                label={atual ? 'Nova chave (deixe em branco para manter a atual)' : 'Chave do provedor'}
                validateStatus={erros.chave ? 'error' : undefined}
                help={erros.chave}
              >
                <Input.Password value={form.chave} autoComplete="new-password" onChange={(e) => setForm({ ...form, chave: e.target.value })} />
              </Form.Item>
              <Form.Item label="Usar esta chave">
                <Switch checked={form.ativa} onChange={(ativa) => setForm({ ...form, ativa })} />
              </Form.Item>
              <Space>
                <Button type="primary" htmlType="submit" loading={criar.isPending || atualizar.isPending}>
                  Salvar
                </Button>
                <Button onClick={() => setEditando(false)}>Cancelar</Button>
              </Space>
            </Form>
          )}
        </Card>
      )}

      <CustosIaCard podeGerenciar={podeGerenciar} />
    </Flex>
  )
}
