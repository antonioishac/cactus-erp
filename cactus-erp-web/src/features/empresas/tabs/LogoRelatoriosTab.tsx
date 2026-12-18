import { useEffect, useMemo } from 'react'
import { Alert, App, Button, Flex, Popconfirm, Skeleton, Typography, Upload } from 'antd'
import { DeleteOutlined, UploadOutlined } from '@ant-design/icons'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { useEnviarLogoEmpresa, useLogoEmpresa, useRemoverLogoEmpresa } from '../queries'

interface LogoRelatoriosTabProps {
  empresaId: number
}

const TAMANHO_MAXIMO = 1024 * 1024

/**
 * Logo que sai no cabeçalho de todos os relatórios (PDF e Excel) da empresa. Sem logo cadastrado,
 * os relatórios usam a marca Cactus. Endpoint próprio (`PUT/DELETE /empresas/{id}/logo`) — não faz
 * parte do formulário principal.
 */
export default function LogoRelatoriosTab({ empresaId }: LogoRelatoriosTabProps) {
  const { message } = App.useApp()
  const { authorities } = useAuth()
  const podeEditar = hasAuthority(authorities, 'CADASTRO_EMPRESA_EDITAR')
  const { data: logo, isLoading } = useLogoEmpresa(empresaId)
  const enviar = useEnviarLogoEmpresa(empresaId)
  const remover = useRemoverLogoEmpresa(empresaId)

  const urlPreview = useMemo(() => (logo ? URL.createObjectURL(logo) : undefined), [logo])
  useEffect(() => () => (urlPreview ? URL.revokeObjectURL(urlPreview) : undefined), [urlPreview])

  const aoEscolher = (arquivo: File) => {
    if (!['image/png', 'image/jpeg'].includes(arquivo.type)) {
      message.error('Use uma imagem PNG ou JPEG.')
    } else if (arquivo.size > TAMANHO_MAXIMO) {
      message.error('O logo deve ter no máximo 1 MB.')
    } else {
      enviar.mutate(arquivo, {
        onSuccess: () => message.success('Logo atualizado. Os próximos relatórios já saem com ele.'),
        onError: (erro) => message.error(erro instanceof Error ? erro.message : 'Falha ao enviar o logo.'),
      })
    }
    return false
  }

  if (isLoading) return <Skeleton active />

  return (
    <Flex vertical gap={16}>
      <Alert
        type="info"
        showIcon
        title="O logo aparece no cabeçalho de todos os relatórios desta empresa (PDF e Excel)."
        description="Prefira PNG com fundo transparente ou branco, em formato horizontal (ex.: 600 × 180 px), até 1 MB. Sem logo cadastrado, os relatórios usam a marca Cactus."
      />
      <Flex
        align="center"
        justify="center"
        style={{ background: '#0E3B2B', borderRadius: 8, padding: 16, maxWidth: 420, height: 120 }}
      >
        <div style={{ background: '#fff', padding: 8, borderRadius: 4, height: 80, display: 'flex', alignItems: 'center' }}>
          {urlPreview ? (
            <img src={urlPreview} alt="Logo da empresa" style={{ maxHeight: 64, maxWidth: 260 }} />
          ) : (
            <Typography.Text type="secondary">Marca Cactus (padrão)</Typography.Text>
          )}
        </div>
      </Flex>
      {podeEditar && (
        <Flex gap={8}>
          <Upload accept="image/png,image/jpeg" showUploadList={false} beforeUpload={aoEscolher}>
            <Button icon={<UploadOutlined />} loading={enviar.isPending}>
              {logo ? 'Trocar logo' : 'Enviar logo'}
            </Button>
          </Upload>
          {logo && (
            <Popconfirm title="Remover o logo?" description="Os relatórios voltam a usar a marca Cactus." onConfirm={() => remover.mutate()}>
              <Button danger icon={<DeleteOutlined />} loading={remover.isPending}>
                Remover
              </Button>
            </Popconfirm>
          )}
        </Flex>
      )}
    </Flex>
  )
}
