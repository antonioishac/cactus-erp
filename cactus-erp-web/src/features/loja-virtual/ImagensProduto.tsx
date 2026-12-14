import { useEffect, useMemo } from 'react'
import { App, Button, Card, Flex, Popconfirm, Space, Tag, Typography, Upload } from 'antd'
import { UploadOutlined } from '@ant-design/icons'
import { useConteudoImagem, useEnviarImagem, useExcluirImagem, useImagens, useTornarImagemPrincipal } from './queries'

const TAMANHO_MAXIMO = 5 * 1024 * 1024
const MAXIMO_IMAGENS = 8

/** A imagem exige token, então não dá para apontar o <img> direto para a API: baixa e usa uma URL local. */
function Miniatura({ produtoId, imagemId }: { produtoId: number; imagemId: number }) {
  const { data } = useConteudoImagem(produtoId, imagemId)
  const url = useMemo(() => (data ? URL.createObjectURL(data) : undefined), [data])
  useEffect(
    () => () => {
      if (url) URL.revokeObjectURL(url)
    },
    [url],
  )
  return (
    <img
      src={url}
      alt="Foto do produto"
      style={{ width: 160, height: 160, objectFit: 'cover', borderRadius: 8, background: '#f0f0f0' }}
    />
  )
}

export default function ImagensProduto({ produtoId, podeGerenciar }: { produtoId: number; podeGerenciar: boolean }) {
  const { message } = App.useApp()
  const { data: imagens = [] } = useImagens(produtoId)
  const enviar = useEnviarImagem(produtoId)
  const tornarPrincipal = useTornarImagemPrincipal(produtoId)
  const excluir = useExcluirImagem(produtoId)

  async function executar(acao: () => Promise<unknown>, sucesso: string) {
    try {
      await acao()
      message.success(sucesso)
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao atualizar as imagens.')
    }
  }

  return (
    <Card
      title="Imagens"
      extra={
        <Upload
          accept="image/jpeg,image/png,image/webp"
          showUploadList={false}
          disabled={!podeGerenciar || imagens.length >= MAXIMO_IMAGENS}
          beforeUpload={(arquivo) => {
            if (arquivo.size > TAMANHO_MAXIMO) {
              message.error(`${arquivo.name}: a imagem passa do limite de 5 MB.`)
            } else {
              void executar(() => enviar.mutateAsync(arquivo), 'Imagem enviada.')
            }
            return false
          }}
        >
          <Button icon={<UploadOutlined />} loading={enviar.isPending} disabled={!podeGerenciar || imagens.length >= MAXIMO_IMAGENS}>
            Enviar imagem
          </Button>
        </Upload>
      }
    >
      {imagens.length === 0 ? (
        <Typography.Text type="secondary">Nenhuma imagem. JPEG, PNG ou WebP, até 5 MB.</Typography.Text>
      ) : (
        <Flex gap={16} wrap>
          {imagens.map((imagem, indice) => (
            <Flex key={imagem.id} vertical gap={8} align="center">
              <Miniatura produtoId={produtoId} imagemId={imagem.id} />
              <Space>
                {indice === 0 ? (
                  <Tag color="success">Principal</Tag>
                ) : (
                  <Button
                    size="small"
                    disabled={!podeGerenciar}
                    onClick={() => executar(() => tornarPrincipal.mutateAsync(imagem.id), 'Imagem principal alterada.')}
                  >
                    Tornar principal
                  </Button>
                )}
                <Popconfirm title="Excluir esta imagem?" onConfirm={() => executar(() => excluir.mutateAsync(imagem.id), 'Imagem excluída.')}>
                  <Button size="small" danger disabled={!podeGerenciar}>
                    Excluir
                  </Button>
                </Popconfirm>
              </Space>
            </Flex>
          ))}
        </Flex>
      )}
    </Card>
  )
}
