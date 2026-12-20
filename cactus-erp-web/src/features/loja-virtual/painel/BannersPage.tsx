import { useEffect, useMemo, useState } from 'react'
import { App, Button, Card, Empty, Flex, Form, Input, Modal, Popconfirm, Radio, Space, Switch, Tag, Typography, Upload } from 'antd'
import { DeleteOutlined, EditOutlined, HolderOutlined, InboxOutlined, PlusOutlined } from '@ant-design/icons'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import SeletorLoja from '../SeletorLoja'
import { useTodasLojas } from '../queries'
import {
  alterarSituacaoBanner,
  enviarImagemBanner,
  excluirBanner,
  reordenarBanners,
  salvarBanner,
  useBanners,
  useConteudoBanner,
  useMutacaoBanner,
  type BannerResponse,
  type PosicaoBanner,
} from './painelApi'

const { Title, Text } = Typography

const POSICAO_LABEL: Record<PosicaoBanner, string> = { HERO: 'Carrossel principal', FAIXA: 'Faixa promocional' }
const TAMANHO_MAXIMO = 3 * 1024 * 1024

function Miniatura({ banner }: { banner: BannerResponse }) {
  const { data } = useConteudoBanner(banner.id, String(banner.temImagem))
  const url = useMemo(() => (data && banner.temImagem ? URL.createObjectURL(data) : undefined), [data, banner.temImagem])
  useEffect(() => () => { if (url) URL.revokeObjectURL(url) }, [url])
  return url ? (
    <img src={url} alt={banner.titulo} style={{ width: 160, height: 64, objectFit: 'cover', borderRadius: 6 }} />
  ) : (
    <div style={{ width: 160, height: 64, borderRadius: 6, background: '#e9efe6', color: '#8a948b', display: 'grid', placeItems: 'center', fontSize: 12 }}>
      sem imagem
    </div>
  )
}

interface FormValores {
  titulo: string
  subtitulo?: string
  textoBotao?: string
  link?: string
  posicao: PosicaoBanner
  inicioEm?: string
  fimEm?: string
}

function BannerModal({ lojaId, banner, onClose }: { lojaId: number; banner: BannerResponse | 'novo'; onClose: () => void }) {
  const { message } = App.useApp()
  const [form] = Form.useForm<FormValores>()
  const [arquivo, setArquivo] = useState<File | undefined>(undefined)
  const edicao = banner === 'novo' ? undefined : banner
  const salvar = useMutacaoBanner(lojaId, async (v: FormValores) => {
    const salvo = await salvarBanner(edicao?.id, {
      lojaId, ...v, inicioEm: v.inicioEm || null, fimEm: v.fimEm || null,
    })
    return arquivo ? enviarImagemBanner(salvo.id, arquivo) : salvo
  })

  async function ok() {
    const v = await form.validateFields()
    try {
      await salvar.mutateAsync(v)
      message.success('Banner salvo.')
      onClose()
    } catch (e) {
      message.error(e instanceof Error ? e.message : 'Falha ao salvar o banner.')
    }
  }

  return (
    <Modal open title={edicao ? 'Editar banner' : 'Novo banner'} okText="Salvar" cancelText="Cancelar" confirmLoading={salvar.isPending} onOk={ok} onCancel={onClose} destroyOnHidden>
      <Form
        form={form}
        name="bannerForm"
        layout="vertical"
        initialValues={{ posicao: 'HERO', ...edicao, inicioEm: edicao?.inicioEm ?? '', fimEm: edicao?.fimEm ?? '' }}
      >
        <Form.Item name="titulo" label="Título" rules={[{ required: true, message: 'Informe o título' }, { max: 120 }]}>
          <Input placeholder="Ex.: Semana do Consumidor" />
        </Form.Item>
        <Form.Item name="subtitulo" label="Subtítulo" rules={[{ max: 200 }]}>
          <Input placeholder="Ex.: Até 40% off em toda a loja" />
        </Form.Item>
        <Flex gap={12}>
          <Form.Item name="textoBotao" label="Texto do botão" rules={[{ max: 40 }]} style={{ flex: 1 }}>
            <Input placeholder="Ver ofertas" />
          </Form.Item>
          <Form.Item name="link" label="Link do botão" rules={[{ max: 300 }]} style={{ flex: 1 }}>
            <Input placeholder="/categoria/ofertas" />
          </Form.Item>
        </Flex>
        <Form.Item name="posicao" label="Posição na home">
          <Radio.Group options={Object.entries(POSICAO_LABEL).map(([value, label]) => ({ value, label }))} />
        </Form.Item>
        <Flex gap={12}>
          <Form.Item name="inicioEm" label="Começa em (opcional)" style={{ flex: 1 }}>
            <Input type="date" />
          </Form.Item>
          <Form.Item name="fimEm" label="Termina em (opcional)" style={{ flex: 1 }}>
            <Input type="date" />
          </Form.Item>
        </Flex>
        <Form.Item label="Imagem" extra="JPEG, PNG ou WebP até 3 MB. Recomendado 1600×600.">
          <Upload.Dragger
            accept="image/jpeg,image/png,image/webp"
            maxCount={1}
            beforeUpload={(f) => {
              if (f.size > TAMANHO_MAXIMO) message.error('A imagem passa do limite de 3 MB.')
              else setArquivo(f)
              return false
            }}
            onRemove={() => setArquivo(undefined)}
          >
            <p className="ant-upload-drag-icon"><InboxOutlined /></p>
            <p>{edicao?.temImagem ? 'Arraste para trocar a imagem' : 'Arraste a imagem ou clique para escolher'}</p>
          </Upload.Dragger>
        </Form.Item>
      </Form>
    </Modal>
  )
}

export default function BannersPage() {
  const { message } = App.useApp()
  const { authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'LOJA_GERENCIAR')
  const [escolhida, setEscolhida] = useState<number | undefined>(undefined)
  const { data: lojas } = useTodasLojas()
  const lojaId = escolhida ?? (lojas?.length === 1 ? lojas[0]?.id : undefined)
  const { data: banners = [], isLoading } = useBanners(lojaId)
  const [aberto, setAberto] = useState<BannerResponse | 'novo' | undefined>(undefined)
  const [arrastando, setArrastando] = useState<number | undefined>(undefined)
  const situacao = useMutacaoBanner(lojaId, (v: { id: number; ativo: boolean }) => alterarSituacaoBanner(v.id, v.ativo ? 'ATIVO' : 'INATIVO'))
  const excluir = useMutacaoBanner(lojaId, (id: number) => excluirBanner(id))
  const reordenar = useMutacaoBanner(lojaId, (v: { posicao: PosicaoBanner; ids: number[] }) => reordenarBanners(lojaId!, v.posicao, v.ids))

  async function soltar(posicao: PosicaoBanner, alvo: number) {
    if (arrastando === undefined || arrastando === alvo) return
    const ids = banners.filter((b) => b.posicao === posicao).map((b) => b.id)
    ids.splice(ids.indexOf(arrastando), 1)
    ids.splice(ids.indexOf(alvo), 0, arrastando)
    setArrastando(undefined)
    try {
      await reordenar.mutateAsync({ posicao, ids })
    } catch (e) {
      message.error(e instanceof Error ? e.message : 'Falha ao reordenar.')
    }
  }

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center" wrap gap={12}>
        <div>
          <Title level={3} style={{ margin: 0 }}>Banners da home</Title>
          <Text type="secondary">Arraste para mudar a ordem. Só os ativos e dentro do agendamento aparecem na loja.</Text>
        </div>
        <Flex gap={12}>
          <SeletorLoja value={lojaId} onChange={setEscolhida} />
          <Button type="primary" icon={<PlusOutlined />} disabled={!podeGerenciar || lojaId === undefined} onClick={() => setAberto('novo')}>
            Novo banner
          </Button>
        </Flex>
      </Flex>

      {lojaId === undefined ? (
        <Card><Empty description="Selecione uma loja" /></Card>
      ) : (
        (['HERO', 'FAIXA'] as PosicaoBanner[]).map((posicao) => {
          const grupo = banners.filter((b) => b.posicao === posicao)
          return (
            <Card key={posicao} title={POSICAO_LABEL[posicao]} loading={isLoading}>
              {grupo.length === 0 ? (
                <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="Nenhum banner nesta posição" />
              ) : (
                <Flex vertical gap={8}>
                  {grupo.map((b) => (
                    <Flex
                      key={b.id}
                      align="center"
                      gap={12}
                      draggable={podeGerenciar}
                      onDragStart={() => setArrastando(b.id)}
                      onDragOver={(e) => e.preventDefault()}
                      onDrop={() => void soltar(posicao, b.id)}
                      style={{ padding: 8, border: '1px solid #e5e8e2', borderRadius: 8, opacity: arrastando === b.id ? 0.4 : 1, background: '#fff' }}
                    >
                      {podeGerenciar && <HolderOutlined style={{ cursor: 'grab', color: '#8a948b' }} />}
                      <Miniatura banner={b} />
                      <div style={{ flex: 1, minWidth: 0 }}>
                        <Text strong>{b.titulo}</Text>
                        {b.subtitulo && <div><Text type="secondary">{b.subtitulo}</Text></div>}
                        <Space size={4} wrap style={{ marginTop: 4 }}>
                          {b.vigente ? <Tag color="success">No ar</Tag> : <Tag>Fora do ar</Tag>}
                          {b.inicioEm && <Tag>a partir de {b.inicioEm.split('-').reverse().join('/')}</Tag>}
                          {b.fimEm && <Tag>até {b.fimEm.split('-').reverse().join('/')}</Tag>}
                        </Space>
                      </div>
                      <Switch
                        checked={b.situacao === 'ATIVO'}
                        disabled={!podeGerenciar}
                        onChange={(ativo) => situacao.mutate({ id: b.id, ativo })}
                        aria-label="Ativo"
                      />
                      <Button icon={<EditOutlined />} disabled={!podeGerenciar} onClick={() => setAberto(b)} aria-label="Editar banner" />
                      <Popconfirm title="Excluir este banner?" onConfirm={() => excluir.mutate(b.id)}>
                        <Button danger icon={<DeleteOutlined />} disabled={!podeGerenciar} aria-label="Excluir banner" />
                      </Popconfirm>
                    </Flex>
                  ))}
                </Flex>
              )}
            </Card>
          )
        })
      )}

      {aberto && lojaId !== undefined && <BannerModal lojaId={lojaId} banner={aberto} onClose={() => setAberto(undefined)} />}
    </Flex>
  )
}
