import { useEffect, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Card, Drawer, Empty, Flex, Input, InputNumber, Segmented, Select, Skeleton, Tag, Typography } from 'antd'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { buscarUsuariosParaSelecao } from '@features/estoque/api'
import { listarProdutos } from '@features/produtos/api'
import { buscarPorCodigo } from './consultaCodigo'
import LeitorCamera, { temLeitorCamera } from './LeitorCamera'
import { chaveOperacao, descartarOperacao, enfileirarTarefa, useFilaOffline } from './filaOffline'
import { useSincronizarContagem } from './useSincronizarContagem'
import {
  cancelarTarefa,
  comprimirFoto,
  concluirTarefa,
  criarTarefa,
  fotoDaTarefa,
  listarTarefas,
  TIPOS,
  type Tarefa,
  type TipoTarefa,
} from './tarefas'

const { Text } = Typography
const mensagem = (e: unknown) => (e as { message?: string })?.message ?? 'Não foi possível concluir.'

function Codigo({ valor, aoMudar }: { valor: string; aoMudar: (v: string) => void }) {
  const [camera, setCamera] = useState(false)
  return (
    <>
      <Flex gap={8}>
        <Input size="large" inputMode="numeric" placeholder="Código de barras" value={valor} onChange={(e) => aoMudar(e.target.value)} />
        {temLeitorCamera() && (
          <Button size="large" onClick={() => setCamera(!camera)}>
            {camera ? 'Fechar' : 'Ler'}
          </Button>
        )}
      </Flex>
      {camera && (
        <LeitorCamera
          aoLer={(c) => {
            aoMudar(c)
            setCamera(false)
          }}
        />
      )}
    </>
  )
}

function Concluir({ tarefa, aoConcluir }: { tarefa: Tarefa; aoConcluir: () => void }) {
  const { message } = App.useApp()
  const [codigo, setCodigo] = useState('')
  const [quantidade, setQuantidade] = useState<number | null>(null)
  const [observacao, setObservacao] = useState('')
  const [foto, setFoto] = useState<string>()
  const { usuarioId, empresaAtivaId } = useAuth()
  const enviar = useMutation({
    networkMode: 'always',
    mutationFn: async () => {
      const conclusao = {
        codigoLido: codigo.trim() || undefined,
        quantidade: quantidade ?? undefined,
        observacao: observacao || undefined,
        fotoBase64: foto,
      }
      const chave = chaveOperacao({ usuarioId: String(usuarioId), tipo: 'tarefa', id: tarefa.id })
      const guardar = () => {
        enfileirarTarefa(String(usuarioId), empresaAtivaId!, tarefa.id, conclusao)
        return 'Sem rede: conclusão guardada no aparelho.'
      }
      if (!navigator.onLine) return guardar()
      try {
        await concluirTarefa(tarefa.id, conclusao)
      } catch (e) {
        const { status } = e as { status?: number }
        if (status && status < 500) throw e
        return guardar()
      }
      descartarOperacao(chave)
      return 'Tarefa concluída.'
    },
    onSuccess: (texto) => {
      message.success(texto)
      aoConcluir()
    },
    onError: (e) => message.error(mensagem(e)),
  })
  const contar = tarefa.tipo === 'CONTAR'

  return (
    <Flex vertical gap={12}>
      {tarefa.instrucao && <Text>{tarefa.instrucao}</Text>}
      {tarefa.exigeCodigo && <Codigo valor={codigo} aoMudar={setCodigo} />}
      <InputNumber
        size="large"
        min={0}
        placeholder={contar ? 'Quantidade contada' : 'Quantidade (opcional)'}
        value={quantidade}
        onChange={setQuantidade}
        style={{ width: '100%' }}
      />
      <Input.TextArea maxLength={500} placeholder="Observação (opcional)" value={observacao} onChange={(e) => setObservacao(e.target.value)} />
      <label>
        <Text type="secondary">Foto (opcional)</Text>
        <input
          type="file"
          accept="image/*"
          capture="environment"
          style={{ display: 'block' }}
          onChange={(e) => {
            const arquivo = e.target.files?.[0]
            if (!arquivo) return setFoto(undefined)
            comprimirFoto(arquivo).then(setFoto, () => message.error('Não foi possível ler a foto.'))
          }}
        />
      </label>
      {foto && <img src={foto} alt="Foto da tarefa" style={{ maxWidth: '100%', borderRadius: 8 }} />}
      <Button
        type="primary"
        size="large"
        block
        disabled={(tarefa.exigeCodigo && !codigo.trim()) || (contar && quantidade === null)}
        loading={enviar.isPending}
        onClick={() => enviar.mutate()}
      >
        Concluir
      </Button>
    </Flex>
  )
}

function Nova({ aoConcluir }: { aoConcluir: () => void }) {
  const { message } = App.useApp()
  const { authorities, usuarioId } = useAuth()
  const listaUsuarios = hasAuthority(authorities, 'SEGURANCA_CONSULTAR')
  const [tipo, setTipo] = useState<TipoTarefa>('REPOR')
  const [titulo, setTitulo] = useState('')
  const [instrucao, setInstrucao] = useState('')
  const [codigo, setCodigo] = useState('')
  const [responsavel, setResponsavel] = useState<{ value: number; label: string }>()
  const [termo, setTermo] = useState<string>()
  const [prazo, setPrazo] = useState('')
  const usuarios = useQuery({
    queryKey: ['mobile', 'tarefas', 'usuarios', termo],
    queryFn: () => buscarUsuariosParaSelecao(termo),
    enabled: listaUsuarios,
  })
  const criar = useMutation({
    mutationFn: async () => {
      let codigos: string[] | undefined
      let nome = titulo.trim()
      if (codigo.trim()) {
        const leitura = await buscarPorCodigo(codigo, async (f) => (await listarProdutos(f, 0, 1)).conteudo)
        if (!leitura) throw new Error('Nenhum produto com esse código.')
        const p = leitura.produto
        // aceita na conclusão qualquer código do produto (unidade ou embalagem)
        const todos = [codigo.trim(), p.gtin, ...(p.codigosBarras?.map((c) => c.codigo) ?? [])]
        codigos = [...new Set(todos.filter((c): c is string => !!c))].slice(0, 8)
        nome ||= `${TIPOS[tipo]}: ${p.nome}`.slice(0, 160)
      }
      await criarTarefa({
        tipo,
        titulo: nome || TIPOS[tipo],
        instrucao: instrucao || undefined,
        codigos,
        responsavelId: responsavel?.value,
        responsavelNome: responsavel?.label,
        prazo: prazo || undefined,
      })
    },
    onSuccess: () => {
      message.success('Tarefa criada.')
      aoConcluir()
    },
    onError: (e) => message.error(mensagem(e)),
  })

  return (
    <Flex vertical gap={12}>
      <Select size="large" value={tipo} onChange={setTipo} options={Object.entries(TIPOS).map(([value, label]) => ({ value, label }))} />
      <Text type="secondary">Produto (opcional; quem concluir terá de ler o código)</Text>
      <Codigo valor={codigo} aoMudar={setCodigo} />
      <Input size="large" maxLength={160} placeholder="Título (opcional)" value={titulo} onChange={(e) => setTitulo(e.target.value)} />
      <Input.TextArea maxLength={500} placeholder="Instruções" value={instrucao} onChange={(e) => setInstrucao(e.target.value)} />
      <Select
        size="large"
        allowClear
        labelInValue
        showSearch
        filterOption={false}
        placeholder="Responsável (vazio = qualquer um)"
        value={responsavel}
        onSearch={setTermo}
        onChange={setResponsavel}
        options={
          listaUsuarios
            ? usuarios.data?.map((u) => ({ value: u.id, label: u.nome }))
            : usuarioId
              ? [{ value: usuarioId, label: 'Eu' }]
              : []
        }
      />
      <Input size="large" type="date" aria-label="Prazo" value={prazo} onChange={(e) => setPrazo(e.target.value)} />
      <Button type="primary" size="large" block loading={criar.isPending} onClick={() => criar.mutate()}>
        Criar tarefa
      </Button>
    </Flex>
  )
}

export default function TarefasTab() {
  const { message } = App.useApp()
  const { authorities, empresaAtivaId, usuarioId } = useAuth()
  useSincronizarContagem()
  const gerente = hasAuthority(authorities, 'ESTOQUE_GERENCIAR')
  const cliente = useQueryClient()
  const [status, setStatus] = useState<Tarefa['status']>('PENDENTE')
  const [aberta, setAberta] = useState<Tarefa | 'nova'>()
  const chave = ['mobile', 'tarefas', empresaAtivaId]
  const consulta = useQuery({ queryKey: [...chave, status], queryFn: () => listarTarefas(status) })
  const copiaDe = `${usuarioId}:${empresaAtivaId}`
  const copia = useFilaOffline((s) => s.tarefas[copiaDe])
  const fila = useFilaOffline((s) => s.fila)
  useEffect(() => {
    const lista = consulta.data
    if (status === 'PENDENTE' && lista) useFilaOffline.setState((s) => ({ tarefas: { ...s.tarefas, [copiaDe]: lista } }))
  }, [consulta.data, status, copiaDe])
  const data = consulta.data ?? (status === 'PENDENTE' ? copia : undefined)
  const { isLoading } = consulta
  const isError = consulta.isError && !data

  const fechar = () => {
    setAberta(undefined)
    void cliente.invalidateQueries({ queryKey: chave })
  }
  const cancelar = useMutation({ mutationFn: cancelarTarefa, onSuccess: fechar, onError: (e) => message.error(mensagem(e)) })
  const verFoto = async (id: number) => {
    try {
      window.location.assign(await fotoDaTarefa(id))
    } catch (e) {
      message.error(mensagem(e))
    }
  }

  return (
    <Flex vertical gap={8}>
      {gerente && (
        <Button type="primary" size="large" onClick={() => setAberta('nova')}>
          Nova tarefa
        </Button>
      )}
      <Segmented
        block
        value={status}
        onChange={setStatus}
        options={[
          { value: 'PENDENTE', label: 'Pendentes' },
          { value: 'CONCLUIDA', label: 'Concluídas' },
        ]}
      />
      {isLoading && <Skeleton active />}
      {isError && <Alert type="error" showIcon title="Não foi possível carregar as tarefas." />}
      {data?.length === 0 && <Empty description="Nenhuma tarefa." />}
      {data?.map((t) => {
        const chaveFila = chaveOperacao({ usuarioId: String(usuarioId), tipo: 'tarefa', id: t.id })
        const pendente = t.status === 'PENDENTE' ? fila[chaveFila] : undefined
        return (
        <Card key={t.id} size="small">
          <Flex vertical gap={6}>
            <Text strong>{t.titulo}</Text>
            <Flex gap={4} wrap>
              <Tag>{TIPOS[t.tipo]}</Tag>
              <Tag>{t.responsavelNome ?? 'Qualquer um'}</Tag>
              {t.prazo && <Tag>até {t.prazo.split('-').reverse().join('/')}</Tag>}
              {t.quantidade != null && <Tag>qtd. {t.quantidade}</Tag>}
            </Flex>
            {t.observacao && <Text type="secondary">{t.observacao}</Text>}
            {t.temFoto && <Button onClick={() => verFoto(t.id)}>Ver foto</Button>}
            {pendente &&
              (pendente.erro ? (
                <Alert
                  type="error"
                  showIcon
                  title={`Recusada: ${pendente.erro}`}
                  action={<Button onClick={() => descartarOperacao(chaveFila)}>Descartar</Button>}
                />
              ) : (
                <Alert type="warning" showIcon title="Concluída no aparelho, aguardando envio." />
              ))}
            {t.status === 'PENDENTE' && (!pendente || pendente.erro) && (
              <Flex gap={8}>
                <Button type="primary" block onClick={() => setAberta(t)}>
                  Concluir
                </Button>
                {gerente && (
                  <Button danger onClick={() => cancelar.mutate(t.id)}>
                    Cancelar
                  </Button>
                )}
              </Flex>
            )}
          </Flex>
        </Card>
        )
      })}
      <Drawer
        placement="bottom"
        size="85%"
        open={!!aberta}
        onClose={() => setAberta(undefined)}
        destroyOnHidden
        title={aberta === 'nova' ? 'Nova tarefa' : aberta?.titulo}
      >
        {aberta === 'nova' ? <Nova aoConcluir={fechar} /> : aberta && <Concluir tarefa={aberta} aoConcluir={fechar} />}
      </Drawer>
    </Flex>
  )
}
