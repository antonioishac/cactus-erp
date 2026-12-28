import { useState } from 'react'
import { App, Button, Modal, Typography } from 'antd'
import dayjs from 'dayjs'
import { comprasApi } from '@shared/api/httpClients'

export default function LinkFornecedorButton({ cotacaoId, fornecedorCotacaoId }: { cotacaoId: number; fornecedorCotacaoId: number }) {
  const { message } = App.useApp()
  const [link, setLink] = useState<{ url: string; expiraEm: string } | null>(null)
  const [ocupado, setOcupado] = useState(false)
  const url = `/api/v1/cotacoes/${cotacaoId}/fornecedores/${fornecedorCotacaoId}/link`

  async function executar(acao: () => Promise<void>) {
    setOcupado(true)
    try {
      await acao()
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha no link do fornecedor.')
    } finally {
      setOcupado(false)
    }
  }

  const gerar = () =>
    executar(async () => {
      const { data } = await comprasApi.post<{ token: string; expiraEm: string }>(url)
      setLink({ url: `${window.location.origin}/cotacao-fornecedor/${data.token}`, expiraEm: data.expiraEm })
    })

  const revogar = () =>
    executar(async () => {
      await comprasApi.delete(url)
      setLink(null)
      message.success('Link revogado.')
    })

  return (
    <>
      <Button size="small" loading={ocupado} onClick={gerar}>
        Link do fornecedor
      </Button>
      <Modal
        title="Link para o fornecedor responder"
        open={link !== null}
        onCancel={() => setLink(null)}
        footer={[
          <Button key="revogar" danger loading={ocupado} onClick={revogar}>
            Revogar
          </Button>,
          <Button key="fechar" type="primary" onClick={() => setLink(null)}>
            Fechar
          </Button>,
        ]}
      >
        {link && (
          <>
            <Typography.Paragraph copyable>{link.url}</Typography.Paragraph>
            <Typography.Text type="secondary">
              Válido até {dayjs(link.expiraEm).format('DD/MM/YYYY HH:mm')}. Copie agora: ele não é exibido de novo, e gerar outro invalida este.
            </Typography.Text>
          </>
        )}
      </Modal>
    </>
  )
}
