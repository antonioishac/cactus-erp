import { useEffect, useMemo, useState } from 'react'
import { App, Button, Card, Flex, Popconfirm, Space, Tag, Typography, Upload } from 'antd'
import { InboxOutlined } from '@ant-design/icons'
import { useQueryClient } from '@tanstack/react-query'
import { reordenarImagensProduto } from './painel/painelApi'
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
      style={{ width: 150, height: 150, pointerEvents: 'none', objectFit: 'cover', borderRadius: 8, background: '#f0f0f0' }}
    />
  )
}

export default function ImagensProduto({ produtoId, podeGerenciar }: { produtoId: number; podeGerenciar: boolean }) {
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const { data: imagens = [] } = useImagens(produtoId)
  const enviar = useEnviarImagem(produtoId)
  const tornarPrincipal = useTornarImagemPrincipal(produtoId)
  const excluir = useExcluirImagem(produtoId)
  const [arrastando, setArrastando] = useState<number | undefined>(undefined)
  const [enviando, setEnviando] = useState(0)

  async function executar(acao: () => Promise<unknown>, sucesso: string) {
    try {
      await acao()
      message.success(sucesso)
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao atualizar as imagens.')
    }
  }

  /** Várias fotos de uma vez (arrastar da pasta); respeita o limite de 8 e envia em sequência para manter a ordem. */
  async function enviarVarias(arquivos: File[]) {
    const vagas = MAXIMO_IMAGENS - imagens.length
    const validos = arquivos.filter((a) => {
      if (a.size > TAMANHO_MAXIMO) message.error(`${a.name}: a imagem passa do limite de 5 MB.`)
      return a.size <= TAMANHO_MAXIMO
    })
    if (validos.length > vagas) message.warning(`Só cabem mais ${vagas} imagem(ns); as demais foram ignoradas.`)
    setEnviando(Math.min(validos.length, vagas))
    for (const arquivo of validos.slice(0, Math.max(vagas, 0))) {
      try {
        await enviar.mutateAsync(arquivo)
      } catch (erro) {
        message.error(`${arquivo.name}: ${erro instanceof Error ? erro.message : 'falha no envio.'}`)
      }
      setEnviando((n) => n - 1)
    }
    setEnviando(0)
  }

  async function soltar(alvo: number) {
    if (arrastando === undefined || arrastando === alvo) return
    const ids = imagens.map((i) => i.id)
    ids.splice(ids.indexOf(arrastando), 1)
    ids.splice(ids.indexOf(alvo), 0, arrastando)
    setArrastando(undefined)
    await executar(async () => {
      await reordenarImagensProduto(produtoId, ids)
      await queryClient.invalidateQueries({ queryKey: ['imagens-produto', produtoId] })
    }, 'Ordem das imagens atualizada.')
  }

  const cheio = imagens.length >= MAXIMO_IMAGENS

  return (
    <Card title={`Imagens (${imagens.length}/${MAXIMO_IMAGENS})`}>
      {podeGerenciar && (
        <Upload.Dragger
          multiple
          accept="image/jpeg,image/png,image/webp"
          showUploadList={false}
          disabled={cheio || enviando > 0}
          style={{ marginBottom: 16 }}
          beforeUpload={(arquivo, lista) => {
            if (arquivo === lista[0]) void enviarVarias(lista as unknown as File[])
            return false
          }}
        >
          <p className="ant-upload-drag-icon"><InboxOutlined /></p>
          <p>{cheio ? 'Limite de imagens atingido' : enviando > 0 ? `Enviando… (${enviando} restante(s))` : 'Arraste as fotos aqui ou clique para escolher (várias de uma vez)'}</p>
          <p style={{ color: '#8a948b' }}>JPEG, PNG ou WebP, até 5 MB cada. A primeira é a principal; arraste as fotos abaixo para reordenar.</p>
        </Upload.Dragger>
      )}
      {imagens.length === 0 ? (
        <Typography.Text type="secondary">Nenhuma imagem ainda.</Typography.Text>
      ) : (
        <Flex gap={16} wrap>
          {imagens.map((imagem, indice) => (
            <Flex
              key={imagem.id}
              vertical
              gap={8}
              align="center"
              draggable={podeGerenciar}
              onDragStart={() => setArrastando(imagem.id)}
              onDragOver={(e) => e.preventDefault()}
              onDrop={() => void soltar(imagem.id)}
              style={{ opacity: arrastando === imagem.id ? 0.4 : 1, cursor: podeGerenciar ? 'grab' : undefined }}
            >
              <Miniatura produtoId={produtoId} imagemId={imagem.id} />
              <Space>
                {indice === 0 ? (
                  <Tag color="success">Principal</Tag>
                ) : (
                  <Button size="small" disabled={!podeGerenciar} onClick={() => executar(() => tornarPrincipal.mutateAsync(imagem.id), 'Imagem principal alterada.')}>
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
