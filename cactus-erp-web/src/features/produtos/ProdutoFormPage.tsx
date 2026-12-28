import { useEffect, useState } from 'react'
import { useLocation, useNavigate, useParams } from 'react-router-dom'
import { Alert, App, Breadcrumb, Button, Card, Flex, Form, Skeleton, Space, Switch, Tabs, Tooltip } from 'antd'
import { ArrowLeftOutlined, SaveOutlined } from '@ant-design/icons'
import { useValidacaoPorAba } from '@shared/hooks/useValidacaoPorAba'
import { useAuth } from '@features/auth/useAuth'
import { DisponibilidadeFilial } from './DisponibilidadeFilial'
import { hasAuthority } from '@features/auth/authority'
import DocumentosEntidadeSection from '@shared/ui/documentos/DocumentosEntidadeSection'
import DadosGeraisTab from './tabs/DadosGeraisTab'
import PrecosEstoqueTab from './tabs/PrecosEstoqueTab'
import HistoricoPrecos from './HistoricoPrecos'
import TributacaoTab from './tabs/TributacaoTab'
import FaixasPrecoTab from './tabs/FaixasPrecoTab'
import ImagensTab from './tabs/ImagensTab'
import { useAtualizarProduto, useCriarProduto, useProduto } from './queries'
import RotulagemTab from './tabs/RotulagemTab'
import CodigosBarrasTab from './tabs/CodigosBarrasTab'
import type { ProdutoCodigoBarrasDTO, ProdutoFaixaPrecoDTO, ProdutoImagemDTO, ProdutoRequest } from './types'
import RegistroIndisponivel from '@shared/ui/RegistroIndisponivel'

const VALORES_PADRAO_NOVO: Partial<ProdutoRequest> = { situacao: 'ATIVO' }

/**
 * Formulário de Produto — mesmo molde de Cliente/Fornecedor (um único `Form`
 * cobrindo Dados Gerais/Preços/Tributação, mais duas listas filhas em estado
 * local — faixas de preço e imagens — mescladas só no submit, mesmo padrão de
 * endereços/contatos/telefones). Diferente deles: a aba Tributação expõe uma
 * ação (`Recalcular tributação padrão`) que só existe depois que o produto já
 * tem id — mesmo gate já usado nas sub-abas de Empresa, mas sem exigir um
 * `<Form>` próprio (o recálculo abre um modal separado, não edita o Form
 * principal).
 */
export default function ProdutoFormPage() {
  const { id } = useParams<{ id: string }>()
  const produtoId = id ? Number(id) : undefined
  const modoEdicao = produtoId !== undefined
  const navigate = useNavigate()
  const { message } = App.useApp()
  const [form] = Form.useForm<ProdutoRequest>()
  // dados vindos de outra tela (ex.: item de NF-e sem produto) para um cadastro novo
  const estado = useLocation().state as { prefill?: Partial<ProdutoRequest>; referencia?: string } | null
  const prefill = modoEdicao ? undefined : estado?.prefill
  const { abaAtiva, setAbaAtiva, validar } = useValidacaoPorAba(form, 'dados-gerais')

  const { data: produto, isLoading: carregando, error: erroRegistro } = useProduto(produtoId)
  const criar = useCriarProduto()
  const atualizar = useAtualizarProduto(produtoId ?? -1)
  const salvando = criar.isPending || atualizar.isPending

  const { authorities } = useAuth()
  const podeSalvar = hasAuthority(authorities, modoEdicao ? 'CADASTRO_PRODUTO_EDITAR' : 'CADASTRO_PRODUTO_CRIAR')

  const valorVenda = Form.useWatch('valorVenda', form) as number | undefined
  const [faixasPreco, setFaixasPreco] = useState<ProdutoFaixaPrecoDTO[]>([])
  const [imagens, setImagens] = useState<ProdutoImagemDTO[]>([])
  const [codigosBarras, setCodigosBarras] = useState<ProdutoCodigoBarrasDTO[]>([])

  /* oxlint-disable react-hooks/set-state-in-effect */
  useEffect(() => {
    if (!produto) return
    setFaixasPreco(produto.faixasPreco)
    setImagens(produto.imagens)
    setCodigosBarras(produto.codigosBarras ?? [])
    form.setFieldsValue(produto)
  }, [produto, form])
  /* oxlint-enable react-hooks/set-state-in-effect */

  async function handleSalvar() {
    const valores = await validar()
    if (!valores) return
    const request: ProdutoRequest = { ...valores, faixasPreco, imagens, codigosBarras }

    try {
      if (modoEdicao) {
        await atualizar.mutateAsync(request)
        message.success('Produto atualizado com sucesso.')
      } else {
        const criado = await criar.mutateAsync(request)
        message.success('Produto criado com sucesso.')
        navigate(`/cadastro-base/produtos/${criado.id}`, { replace: true })
        return
      }
    } catch (erro) {
      const mensagem = erro instanceof Error ? erro.message : 'Falha ao salvar produto.'
      message.error(mensagem)
    }
  }

  if (erroRegistro && !produto) return <RegistroIndisponivel erro={erroRegistro} voltarPara="/cadastro-base/produtos" />

  if (modoEdicao && carregando) {
    return (
      <Card>
        <Skeleton active paragraph={{ rows: 8 }} />
      </Card>
    )
  }

  return (
    <Flex vertical gap={16}>
      <Breadcrumb
        items={[
          { title: <a onClick={() => navigate('/cadastro-base/produtos')}>Produtos</a> },
          { title: modoEdicao ? produto?.nome : 'Novo produto' },
        ]}
      />

      {prefill && estado?.referencia && <Alert type="info" showIcon title={`Dados da nota: ${estado.referencia}`} />}

      <Card>
        <Form form={form} layout="vertical" initialValues={{ ...VALORES_PADRAO_NOVO, ...prefill }} disabled={!podeSalvar}>
          <Flex justify="flex-end" wrap="wrap" gap={16} style={{ marginBottom: 24 }}>
            <Space size="large">
              <Form.Item
                name="situacao"
                valuePropName="checked"
                noStyle
                normalize={(v: boolean) => (v ? 'ATIVO' : 'INATIVO')}
                getValueProps={(v: string) => ({ checked: v === 'ATIVO' })}
              >
                <Switch checkedChildren="Ativo" unCheckedChildren="Inativo" />
              </Form.Item>
              {produtoId !== undefined && <DisponibilidadeFilial produtoId={produtoId} podeEditar={podeSalvar} />}
              <Button icon={<ArrowLeftOutlined />} onClick={() => navigate('/cadastro-base/produtos')}>
                Cancelar
              </Button>
              <Tooltip title={podeSalvar ? undefined : 'Você não tem permissão para salvar alterações em produtos'}>
                <Button
                  type="primary"
                  icon={<SaveOutlined />}
                  loading={salvando}
                  disabled={!podeSalvar}
                  onClick={handleSalvar}
                >
                  Salvar
                </Button>
              </Tooltip>
            </Space>
          </Flex>

          <Tabs
            activeKey={abaAtiva}
            onChange={setAbaAtiva}
            items={[
              {
                key: 'dados-gerais',
                forceRender: true,
                label: 'Dados Gerais',
                children: <DadosGeraisTab produtoGrupoIdInicial={produto?.produtoGrupoId} />,
              },
              {
                key: 'precos-estoque',
                forceRender: true,
                label: 'Preços & Estoque',
                children: (
                  <>
                    <PrecosEstoqueTab />
                    {produtoId !== undefined && <HistoricoPrecos produtoId={produtoId} />}
                  </>
                ),
              },
              {
                key: 'tributacao',
                forceRender: true,
                label: 'Tributação',
                children: <TributacaoTab produto={produto} />,
              },
              {
                key: 'faixas-preco',
                label: `Faixas de Preço / Promoções (${faixasPreco.length})`,
                children: <FaixasPrecoTab faixas={faixasPreco} onChange={setFaixasPreco} valorVenda={valorVenda} somenteLeitura={!podeSalvar} />,
              },
              {
                key: 'imagens',
                label: `Imagens (${imagens.length})`,
                children: <ImagensTab imagens={imagens} onChange={setImagens} somenteLeitura={!podeSalvar} />,
              },
              {
                key: 'codigos-barras',
                label: `Códigos de barras (${codigosBarras.length})`,
                children: <CodigosBarrasTab codigos={codigosBarras} onChange={setCodigosBarras} somenteLeitura={!podeSalvar} />,
              },
              {
                key: 'rotulagem',
                label: 'Rotulagem',
                children: (
                  <RotulagemTab produtoId={produtoId} nome={produto?.nome} codigo={produto?.gtin || produto?.codigoInterno} somenteLeitura={!podeSalvar} />
                ),
              },
              {
                key: 'documentos',
                label: 'Documentos',
                children: <DocumentosEntidadeSection entidadeTipo="PRODUTO" entidadeId={produtoId} />,
              },
            ]}
          />
        </Form>
      </Card>
    </Flex>
  )
}
