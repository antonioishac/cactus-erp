import { useEffect, useMemo, useState, type ReactElement } from 'react'
import { Alert, App, Button, Card, Col, ColorPicker, Empty, Flex, Form, Input, InputNumber, Row, Segmented, Select, Space, Switch, Tabs, Typography, Upload } from 'antd'
import { ArrowDownOutlined, ArrowUpOutlined, DeleteOutlined, UploadOutlined } from '@ant-design/icons'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import LojaShell from './LojaShell'
import LogoLoja from '../LogoLoja'
import {
  baixarImagemMarca,
  enviarImagemMarca,
  removerImagemMarca,
  salvarTema,
  useTema,
  type TemaRequest,
  type TemaResponse,
  type TipoImagemMarca,
} from './adminApi'

const { Text } = Typography

const FONTES = ['Inter', 'Roboto', 'Open Sans', 'Lato', 'Montserrat', 'Poppins', 'Nunito', 'Playfair Display', 'Lora', 'Merriweather', 'Raleway', 'Oswald', 'DM Sans', 'Work Sans', 'Source Sans 3', 'Rubik', 'Manrope', 'Sistema']
const SECOES = ['BANNERS', 'BENEFICIOS', 'CATEGORIAS', 'DESTAQUES', 'PROMOCOES', 'MARCAS', 'NEWSLETTER']
const SECAO_LABEL: Record<string, string> = {
  BANNERS: 'Banners',
  BENEFICIOS: 'Benefícios da loja',
  CATEGORIAS: 'Categorias',
  DESTAQUES: 'Produtos em destaque',
  PROMOCOES: 'Promoções',
  MARCAS: 'Marcas',
  NEWSLETTER: 'Newsletter',
}
const PADRAO = { corPrimaria: '#1A8754', corSecundaria: '#0E3B2B', corDestaque: '#F59E0B', corFundo: '#FFFFFF', corTexto: '#1A1A1A', corFundoEscuro: '#0B2219', corTextoEscuro: '#F5F7F2' }

type Valores = TemaRequest & { secoes: { secao: string; ativa: boolean }[] }

function aPartirDaResposta(t: TemaResponse): Valores {
  const secoesSalvas = t.homeSecoes ?? []
  const restantes = SECOES.filter((s) => !secoesSalvas.some((x) => x.secao === s)).map((s) => ({ secao: s, ativa: false }))
  return {
    corPrimaria: t.cores.primaria ?? PADRAO.corPrimaria,
    corSecundaria: t.cores.secundaria ?? PADRAO.corSecundaria,
    corDestaque: t.cores.destaque ?? PADRAO.corDestaque,
    corFundo: t.cores.fundo ?? PADRAO.corFundo,
    corTexto: t.cores.texto ?? PADRAO.corTexto,
    corFundoEscuro: t.cores.fundoEscuro ?? PADRAO.corFundoEscuro,
    corTextoEscuro: t.cores.textoEscuro ?? PADRAO.corTextoEscuro,
    fonte: t.estilo.fonte,
    raioBorda: t.estilo.raioBorda,
    estiloBotao: t.estilo.estiloBotao,
    estiloCard: t.estilo.estiloCard,
    densidade: t.estilo.densidade,
    modoTema: t.estilo.modoTema,
    colunasGrade: t.estilo.colunasGrade,
    secoes: [...secoesSalvas, ...restantes],
    cssCustomizado: t.cssCustomizado ?? '',
    moeda: t.localizacao.moeda,
    idioma: t.localizacao.idioma,
    textoParcelamento: t.textos.textoParcelamento ?? '',
    avisoTopo: t.textos.avisoTopo ?? '',
    avisoLink: t.textos.avisoLink ?? '',
  }
}

function CampoCor({ name, label }: { name: keyof typeof PADRAO; label: string }) {
  return (
    <Form.Item name={name} label={label} getValueFromEvent={(c: { toHexString: () => string }) => c.toHexString().slice(0, 7)}>
      <ColorPicker showText disabledAlpha format="hex" />
    </Form.Item>
  )
}

function UploadMarca({ lojaId, tipo, titulo, ajuda, podeGerenciar }: { lojaId: number; tipo: TipoImagemMarca; titulo: string; ajuda: string; podeGerenciar: boolean }) {
  const { message } = App.useApp()
  const [url, setUrl] = useState<string>()
  const [versao, setVersao] = useState(0)
  useEffect(() => {
    let objeto: string | undefined
    baixarImagemMarca(lojaId, tipo)
      .then((b) => {
        objeto = URL.createObjectURL(b)
        setUrl(objeto)
      })
      .catch(() => setUrl(undefined))
    return () => {
      if (objeto) URL.revokeObjectURL(objeto)
    }
  }, [lojaId, tipo, versao])
  return (
    <Flex gap={12} align="center" style={{ marginBottom: 12 }}>
      <div style={{ width: 64, height: 64, border: '1px dashed #d0d5cc', borderRadius: 8, display: 'grid', placeItems: 'center', background: tipo === 'logo-escuro' ? '#0B2219' : '#fafafa' }}>
        {url ? <img src={url} alt={titulo} style={{ maxWidth: 56, maxHeight: 56 }} /> : <Text type="secondary" style={{ fontSize: 11 }}>sem imagem</Text>}
      </div>
      <div>
        <div>
          <b>{titulo}</b>
        </div>
        <Text type="secondary" style={{ fontSize: 12 }}>{ajuda}</Text>
        <div>
          <Space>
            <Upload
              accept="image/png,image/jpeg,image/webp,image/x-icon"
              showUploadList={false}
              disabled={!podeGerenciar}
              beforeUpload={async (f) => {
                try {
                  await enviarImagemMarca(lojaId, tipo, f)
                  setVersao((v) => v + 1)
                  message.success(`${titulo} atualizado.`)
                } catch (e) {
                  message.error(e instanceof Error ? e.message : 'Falha no envio.')
                }
                return false
              }}
            >
              <Button size="small" icon={<UploadOutlined />} disabled={!podeGerenciar}>Enviar</Button>
            </Upload>
            {url && (
              <Button
                size="small"
                danger
                icon={<DeleteOutlined />}
                aria-label={`Remover ${titulo}`}
                disabled={!podeGerenciar}
                onClick={async () => {
                  await removerImagemMarca(lojaId, tipo)
                  setVersao((v) => v + 1)
                }}
              />
            )}
          </Space>
        </div>
      </div>
    </Flex>
  )
}

function Previa({ v: entrada, nome, modo }: { v: Valores; nome: string; modo: 'claro' | 'escuro' }) {
  const v = entrada
  const escuro = modo === 'escuro'
  const fundo = (escuro ? v.corFundoEscuro : v.corFundo) ?? '#fff'
  const texto = (escuro ? v.corTextoEscuro : v.corTexto) ?? '#111'
  const primaria = v.corPrimaria ?? PADRAO.corPrimaria
  const secundaria = v.corSecundaria ?? PADRAO.corSecundaria
  const destaque = v.corDestaque ?? PADRAO.corDestaque
  const raio = v.raioBorda ?? 8
  const raioBotao = v.estiloBotao === 'QUADRADO' ? 0 : v.estiloBotao === 'PILULA' ? 999 : raio
  const gap = v.densidade === 'COMPACTA' ? 6 : v.densidade === 'ESPACOSA' ? 20 : 12
  const colunas = Math.min(v.colunasGrade ?? 4, 4)
  const card = (i: number) => (
    <div
      key={i}
      style={{
        background: escuro ? '#ffffff12' : '#fff',
        border: v.estiloCard === 'BORDA' ? `1px solid ${texto}33` : 'none',
        boxShadow: v.estiloCard === 'SOMBRA' ? '0 2px 8px #0002' : 'none',
        borderRadius: raio,
        padding: gap,
      }}
    >
      <div style={{ height: 46, background: `${primaria}22`, borderRadius: Math.max(raio - 2, 0), marginBottom: 6 }} />
      <div style={{ fontSize: 12 }}>Produto {i}</div>
      <div style={{ fontSize: 12, color: destaque, fontWeight: 600 }}>R$ 99,90</div>
    </div>
  )
  const blocos: Record<string, ReactElement> = {
    BANNERS: (
      <div key="b" style={{ background: secundaria, color: '#fff', borderRadius: raio, padding: 16 }}>
        <b>Banner principal</b>
        <div>
          <span style={{ display: 'inline-block', marginTop: 8, background: primaria, color: '#fff', padding: '4px 12px', borderRadius: raioBotao, fontSize: 12 }}>Comprar</span>
        </div>
      </div>
    ),
    BENEFICIOS: <div key="be" style={{ fontSize: 12, textAlign: 'center', opacity: 0.8 }}>✔ Frete grátis · ✔ Troca fácil · ✔ Compra segura</div>,
    CATEGORIAS: <div key="c" style={{ fontSize: 12 }}>Categorias: Roupas · Calçados · Acessórios</div>,
    DESTAQUES: (
      <div key="d" style={{ display: 'grid', gridTemplateColumns: `repeat(${colunas}, 1fr)`, gap }}>
        {Array.from({ length: colunas }, (_, i) => card(i + 1))}
      </div>
    ),
    PROMOCOES: <div key="p" style={{ fontSize: 12, color: destaque, fontWeight: 600 }}>🔥 Promoções da semana</div>,
    MARCAS: <div key="m" style={{ fontSize: 12, opacity: 0.7 }}>Marcas parceiras</div>,
    NEWSLETTER: <div key="n" style={{ fontSize: 12, opacity: 0.7 }}>Receba novidades por e-mail</div>,
  }
  return (
    <div style={{ fontFamily: v.fonte && v.fonte !== 'Sistema' ? `'${v.fonte}', sans-serif` : 'system-ui', background: fundo, color: texto, borderRadius: 10, overflow: 'hidden', border: '1px solid #e5e8e2' }}>
      {v.avisoTopo && <div style={{ background: secundaria, color: '#fff', textAlign: 'center', padding: '5px 8px', fontSize: 12 }}>{v.avisoTopo}</div>}
      <div style={{ padding: 12, display: 'flex', justifyContent: 'space-between', alignItems: 'center', borderBottom: `1px solid ${texto}22` }}>
        <b style={{ color: primaria, fontSize: 16 }}>{nome}</b>
        <span style={{ fontSize: 12 }}>Início · Produtos · Contato</span>
      </div>
      <div style={{ padding: 12, display: 'grid', gap: gap + 4 }}>
        {(v.secoes ?? []).filter((s) => s.ativa).map((s) => blocos[s.secao])}
        {v.textoParcelamento && <div style={{ fontSize: 12, opacity: 0.8 }}>{v.textoParcelamento}</div>}
      </div>
      <div style={{ background: secundaria, color: '#e9efe6', padding: 10, fontSize: 11 }}>Rodapé da loja</div>
    </div>
  )
}

function Editor({ lojaId, podeGerenciar }: { lojaId: number; podeGerenciar: boolean }) {
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const { data, isLoading, isError } = useTema(lojaId)
  const [form] = Form.useForm<Valores>()
  const [modo, setModo] = useState<'claro' | 'escuro'>('claro')
  const vivo = Form.useWatch([], form) as Valores | undefined
  useEffect(() => {
    if (data) form.setFieldsValue(aPartirDaResposta(data))
  }, [data, form])
  const salvar = useMutation({
    mutationFn: (v: Valores) => {
      const { secoes, ...resto } = v
      const body: TemaRequest = {
        ...resto,
        homeSecoes: secoes,
        cssCustomizado: resto.cssCustomizado || null,
        textoParcelamento: resto.textoParcelamento || null,
        avisoTopo: resto.avisoTopo || null,
        avisoLink: resto.avisoLink || null,
      }
      return salvarTema(lojaId, body)
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['loja-tema', lojaId] }),
  })
  async function enviar() {
    const v = await form.validateFields()
    try {
      await salvar.mutateAsync({ ...aPartirDaResposta(data as TemaResponse), ...v })
      message.success('Tema publicado. A vitrine já usa o novo visual.')
    } catch (e) {
      message.error(e instanceof Error ? e.message : 'Falha ao salvar o tema.')
    }
  }
  function mover(i: number, d: number) {
    const lista = [...(form.getFieldValue('secoes') as Valores['secoes'])]
    const alvo = i + d
    if (alvo < 0 || alvo >= lista.length) return
    ;[lista[i], lista[alvo]] = [lista[alvo]!, lista[i]!]
    form.setFieldValue('secoes', lista)
  }
  const atual = useMemo(() => ({ ...(data ? aPartirDaResposta(data) : { secoes: [] }), ...(vivo ?? {}) }) as Valores, [data, vivo])

  if (isError) return <Alert type="warning" showIcon title="Não foi possível carregar o tema desta loja." />
  const fonte = (vivo?.fonte ?? data?.estilo.fonte)

  return (
    <Row gutter={[16, 16]}>
      <Col xs={24} xl={13}>
        <Card loading={isLoading}>
          <Form form={form} name="temaForm" layout="vertical" disabled={!podeGerenciar}>
            <Tabs
              items={[
                {
                  key: 'marca',
                  label: 'Marca',
                  children: (
                    <>
                      <Form.Item label="Logo (fundo claro)">
                        <LogoLoja lojaId={lojaId} />
                      </Form.Item>
                      <UploadMarca lojaId={lojaId} tipo="logo-escuro" titulo="Logo para fundo escuro" ajuda="PNG, JPEG ou WebP até 1 MB" podeGerenciar={podeGerenciar} />
                      <UploadMarca lojaId={lojaId} tipo="favicon" titulo="Favicon" ajuda="Ícone da aba do navegador, até 256 KB" podeGerenciar={podeGerenciar} />
                      <UploadMarca lojaId={lojaId} tipo="imagem-social" titulo="Imagem de compartilhamento" ajuda="Aparece ao compartilhar o link (até 2 MB)" podeGerenciar={podeGerenciar} />
                    </>
                  ),
                },
                {
                  key: 'cores',
                  label: 'Cores',
                  children: (
                    <Flex wrap gap={20}>
                      <CampoCor name="corPrimaria" label="Principal (botões, links)" />
                      <CampoCor name="corSecundaria" label="Secundária (topo, rodapé)" />
                      <CampoCor name="corDestaque" label="Destaque (ofertas)" />
                      <CampoCor name="corFundo" label="Fundo (claro)" />
                      <CampoCor name="corTexto" label="Texto (claro)" />
                      <CampoCor name="corFundoEscuro" label="Fundo (escuro)" />
                      <CampoCor name="corTextoEscuro" label="Texto (escuro)" />
                    </Flex>
                  ),
                },
                {
                  key: 'estilo',
                  label: 'Estilo',
                  children: (
                    <>
                      <Form.Item name="fonte" label="Fonte">
                        <Select showSearch options={FONTES.map((f) => ({ value: f, label: f }))} />
                      </Form.Item>
                      <Form.Item name="raioBorda" label="Arredondamento dos cantos (px)">
                        <InputNumber min={0} max={32} />
                      </Form.Item>
                      <Form.Item name="estiloBotao" label="Botões">
                        <Segmented options={[{ value: 'ARREDONDADO', label: 'Arredondado' }, { value: 'QUADRADO', label: 'Quadrado' }, { value: 'PILULA', label: 'Pílula' }]} />
                      </Form.Item>
                      <Form.Item name="estiloCard" label="Cartões de produto">
                        <Segmented options={[{ value: 'PLANO', label: 'Plano' }, { value: 'BORDA', label: 'Borda' }, { value: 'SOMBRA', label: 'Sombra' }]} />
                      </Form.Item>
                      <Form.Item name="densidade" label="Espaçamento">
                        <Segmented options={[{ value: 'COMPACTA', label: 'Compacto' }, { value: 'CONFORTAVEL', label: 'Confortável' }, { value: 'ESPACOSA', label: 'Espaçoso' }]} />
                      </Form.Item>
                      <Form.Item name="modoTema" label="Modo">
                        <Segmented options={[{ value: 'CLARO', label: 'Claro' }, { value: 'ESCURO', label: 'Escuro' }, { value: 'AUTOMATICO', label: 'Automático' }]} />
                      </Form.Item>
                      <Form.Item name="colunasGrade" label="Produtos por linha (desktop)">
                        <InputNumber min={2} max={6} />
                      </Form.Item>
                    </>
                  ),
                },
                {
                  key: 'home',
                  label: 'Página inicial',
                  children: (
                    <>
                      <Text type="secondary">Ligue as seções que quer exibir e arraste na ordem com as setas.</Text>
                      <Form.List name="secoes">
                        {(campos) =>
                          campos.map((c, i) => (
                            <Flex key={c.key} align="center" gap={8} style={{ padding: '6px 0', borderBottom: '1px solid #f0f0f0' }}>
                              <Form.Item name={[c.name, 'ativa']} valuePropName="checked" noStyle>
                                <Switch size="small" />
                              </Form.Item>
                              <Form.Item shouldUpdate noStyle>
                                {() => <span style={{ flex: 1 }}>{SECAO_LABEL[form.getFieldValue(['secoes', c.name, 'secao']) as string]}</span>}
                              </Form.Item>
                              <Button size="small" icon={<ArrowUpOutlined />} aria-label="Subir seção" disabled={i === 0} onClick={() => mover(i, -1)} />
                              <Button size="small" icon={<ArrowDownOutlined />} aria-label="Descer seção" disabled={i === campos.length - 1} onClick={() => mover(i, 1)} />
                              <Form.Item name={[c.name, 'secao']} hidden>
                                <Input />
                              </Form.Item>
                            </Flex>
                          ))
                        }
                      </Form.List>
                    </>
                  ),
                },
                {
                  key: 'textos',
                  label: 'Textos e região',
                  children: (
                    <>
                      <Form.Item name="avisoTopo" label="Barra de aviso no topo" rules={[{ max: 160 }]}>
                        <Input />
                      </Form.Item>
                      <Form.Item name="avisoLink" label="Link da barra de aviso" rules={[{ pattern: /^$|^(\/|https?:\/\/)\S*$/, message: 'Use /caminho ou URL http(s)' }]}>
                        <Input placeholder="/pagina/promocao" />
                      </Form.Item>
                      <Form.Item name="textoParcelamento" label="Texto de parcelamento" rules={[{ max: 160 }]}>
                        <Input placeholder="em até 6x sem juros" />
                      </Form.Item>
                      <Flex gap={12}>
                        <Form.Item name="moeda" label="Moeda" style={{ width: 120 }}>
                          <Select options={[{ value: 'BRL', label: 'BRL' }, { value: 'USD', label: 'USD' }, { value: 'EUR', label: 'EUR' }]} />
                        </Form.Item>
                        <Form.Item name="idioma" label="Idioma" style={{ width: 160 }}>
                          <Select options={[{ value: 'pt-BR', label: 'Português (BR)' }, { value: 'en', label: 'English' }, { value: 'es', label: 'Español' }]} />
                        </Form.Item>
                      </Flex>
                    </>
                  ),
                },
                {
                  key: 'css',
                  label: 'CSS avançado',
                  children: (
                    <Form.Item name="cssCustomizado" label="CSS personalizado" extra="Validado ao salvar: sem @import, expression, javascript: nem url() fora de https." rules={[{ max: 5000 }]}>
                      <Input.TextArea rows={10} style={{ fontFamily: 'monospace' }} />
                    </Form.Item>
                  ),
                },
              ]}
            />
            <Button type="primary" onClick={enviar} loading={salvar.isPending} disabled={!podeGerenciar || !data}>
              Publicar tema
            </Button>
          </Form>
        </Card>
      </Col>
      <Col xs={24} xl={11}>
        <Card
          title="Prévia ao vivo"
          extra={<Segmented size="small" value={modo} onChange={(m) => setModo(m as 'claro' | 'escuro')} options={[{ value: 'claro', label: 'Claro' }, { value: 'escuro', label: 'Escuro' }]} />}
          style={{ position: 'sticky', top: 72 }}
        >
          {fonte && fonte !== 'Sistema' && (
            // eslint-disable-next-line jsx-a11y/no-redundant-roles
            <link rel="stylesheet" href={`https://fonts.googleapis.com/css2?family=${encodeURIComponent(fonte).replace(/%20/g, '+')}:wght@400;600&display=swap`} />
          )}
          {data ? <Previa v={atual} nome={data.loja.nome} modo={modo} /> : <Empty />}
        </Card>
      </Col>
    </Row>
  )
}

export default function TemaEditorPage() {
  return (
    <LojaShell titulo="Aparência da loja" descricao="Cores, fontes, estilo, página inicial e identidade — com prévia ao vivo.">
      {(ctx) => <Editor {...ctx} />}
    </LojaShell>
  )
}
