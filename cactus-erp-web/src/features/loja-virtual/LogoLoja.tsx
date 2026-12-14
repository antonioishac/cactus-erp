import { useEffect, useMemo } from 'react'
import { App, Button, Space, Upload } from 'antd'
import { UploadOutlined } from '@ant-design/icons'
import { useAlterarLogo, useLoja, useLogoLoja } from './queries'

export default function LogoLoja({ lojaId }: { lojaId: number }) {
  const { message } = App.useApp()
  const { data: loja } = useLoja(lojaId)
  const { data } = useLogoLoja(lojaId, loja?.logoChave)
  const alterar = useAlterarLogo(lojaId)
  const url = useMemo(() => (data ? URL.createObjectURL(data) : undefined), [data])
  useEffect(
    () => () => {
      if (url) URL.revokeObjectURL(url)
    },
    [url],
  )

  async function executar(arquivo: File | null) {
    try {
      await alterar.mutateAsync(arquivo)
      message.success(arquivo ? 'Logo atualizado.' : 'Logo removido.')
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao atualizar o logo.')
    }
  }

  return (
    <Space>
      {loja?.logoChave && url && <img src={url} alt="Logo da loja" style={{ maxHeight: 44, maxWidth: 160 }} />}
      <Upload
        accept="image/jpeg,image/png,image/webp"
        showUploadList={false}
        beforeUpload={(arquivo) => {
          if (arquivo.size > 1024 * 1024) message.error('O logo passa do limite de 1 MB.')
          else void executar(arquivo)
          return false
        }}
      >
        <Button icon={<UploadOutlined />} loading={alterar.isPending}>
          Enviar logo
        </Button>
      </Upload>
      {loja?.logoChave && (
        <Button danger onClick={() => void executar(null)}>
          Remover
        </Button>
      )}
    </Space>
  )
}
