import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useMutation } from '@tanstack/react-query'
import { Alert, Button, Card, Flex, Input, Typography, Upload } from 'antd'
import { UploadOutlined } from '@ant-design/icons'
import { useAuth } from '@features/auth/useAuth'
import { comprasApi } from '@shared/api/httpClients'
import type { PageResponse } from '@shared/api/pageResponse'
import { listarDfeDocumentos } from '@features/fiscal/dfeApi'
import { useEnviarXml, useImportarDoDfe, type ImportacaoNfeResumo } from '@features/compras/importacaoNfe'
import LeitorCamera, { temLeitorCamera } from './LeitorCamera'
import { chaveDeAcesso, ehNfe } from './chaveNfe'

const { Text } = Typography
const mensagem = (e: unknown) => (e as { message?: string })?.message ?? 'Não foi possível concluir.'

/** Entrada de mercadoria pelo celular: chave do DANFE ou XML, caindo na prévia da importação. */
export default function EntradaNotaTab() {
  const navigate = useNavigate()
  const { empresaAtivaId } = useAuth()
  const [texto, setTexto] = useState('')
  const [camera, setCamera] = useState(false)
  const enviar = useEnviarXml()
  const importar = useImportarDoDfe()
  const abrir = (id: number) => navigate(`/compras/entradas-nfe/${id}`)

  const buscar = useMutation({
    mutationFn: async (chave: string) => {
      const empresaId = empresaAtivaId!
      const { data } = await comprasApi.get<PageResponse<ImportacaoNfeResumo>>('/api/v1/importacoes-nfe', {
        params: { busca: chave, size: 10 },
      })
      const existente = data.conteudo.find((i) => i.empresaId === empresaId && i.situacao !== 'DESCARTADA' && i.situacao !== 'ESTORNADA')
      if (existente) return abrir(existente.id)
      const [doc] = (await listarDfeDocumentos(empresaId, 0, 1, undefined, chave)).conteudo
      if (!doc) throw new Error('Nota não encontrada no DF-e. Envie o XML.')
      if (doc.tipoConteudo !== 'COMPLETO') throw new Error('Só há o resumo no DF-e: manifeste a ciência ou envie o XML.')
      if (doc.situacaoNfe === 'CANCELADA' || doc.situacaoNfe === 'DENEGADA') throw new Error('Nota cancelada ou denegada.')
      const importacao = await importar.mutateAsync(doc.id)
      if (importacao) abrir(importacao.id)
    },
  })

  const chave = chaveDeAcesso(texto)
  const erro = buscar.error ?? enviar.error

  return (
    <Card>
      <Flex vertical gap={12}>
        <Input.TextArea
          autoSize
          size="large"
          placeholder="Chave de acesso (44 dígitos)"
          value={texto}
          onChange={(e) => {
            setTexto(e.target.value)
            buscar.reset()
          }}
        />
        {temLeitorCamera() && (
          <Button size="large" onClick={() => setCamera(!camera)}>
            {camera ? 'Fechar câmera' : 'Ler código de barras ou QR do DANFE'}
          </Button>
        )}
        {camera && (
          <LeitorCamera
            formatos={['code_128', 'qr_code']}
            aoLer={(lido) => {
              setTexto(chaveDeAcesso(lido) ?? lido)
              buscar.reset()
              setCamera(false)
            }}
          />
        )}
        {texto.trim() && !chave && <Text type="warning">Chave incompleta ou inválida.</Text>}
        {chave && !ehNfe(chave) && <Text type="warning">Não é uma NF-e (modelo 55).</Text>}
        <Button
          type="primary"
          size="large"
          disabled={!chave || !ehNfe(chave) || !empresaAtivaId}
          loading={buscar.isPending}
          onClick={() => buscar.mutate(chave!)}
        >
          Buscar nota
        </Button>
        <Upload
          accept=".xml"
          showUploadList={false}
          disabled={!empresaAtivaId}
          beforeUpload={(arquivo) => {
            buscar.reset()
            enviar.mutate({ empresaId: empresaAtivaId!, arquivo }, { onSuccess: (i) => i && abrir(i.id) })
            return false
          }}
        >
          <Button size="large" block icon={<UploadOutlined />} disabled={!empresaAtivaId} loading={enviar.isPending}>
            Enviar XML
          </Button>
        </Upload>
        {erro && <Alert type="warning" showIcon title={mensagem(erro)} />}
      </Flex>
    </Card>
  )
}
