import { useEffect } from 'react'
import { App, Button, Card, Form, Input, InputNumber, Switch, Tabs } from 'antd'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import LojaShell from './LojaShell'
import ModelosEmailCard from './ModelosEmailCard'
import HorariosCard from './HorariosCard'
import EntregaCard from './EntregaCard'
import { salvarConfiguracao, useConfiguracao, type ConfiguracaoLoja } from './adminApi'

function Formulario({ lojaId, podeGerenciar }: { lojaId: number; podeGerenciar: boolean }) {
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const { data, isLoading } = useConfiguracao(lojaId)
  const [form] = Form.useForm<ConfiguracaoLoja>()
  useEffect(() => {
    if (data) form.setFieldsValue(data)
  }, [data, form])
  const salvar = useMutation({
    mutationFn: (v: ConfiguracaoLoja) => salvarConfiguracao(lojaId, v),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['loja-config', lojaId] }),
  })
  async function enviar() {
    const valores = await form.validateFields()
    try {
      // PUT substitui tudo: mescla com o que veio do servidor para não apagar campos de outras abas
      await salvar.mutateAsync({ ...data, ...valores } as ConfiguracaoLoja)
      message.success('Configuração salva.')
    } catch (e) {
      message.error(e instanceof Error ? e.message : 'Falha ao salvar.')
    }
  }
  const sw = { valuePropName: 'checked' as const }
  return (
    <Card loading={isLoading}>
      <Form form={form} name="configLojaForm" layout="vertical" disabled={!podeGerenciar}>
        <Tabs
          items={[
            {
              key: 'seo',
              label: 'SEO e rastreio',
              children: (
                <>
                  <Form.Item name="seoTitulo" label="Título da loja nos buscadores" extra="Até 70 caracteres" rules={[{ max: 70 }]}>
                    <Input showCount maxLength={70} />
                  </Form.Item>
                  <Form.Item name="seoDescricao" label="Descrição para buscadores" rules={[{ max: 160 }]}>
                    <Input.TextArea rows={2} showCount maxLength={160} />
                  </Form.Item>
                  <Form.Item name="seoPalavras" label="Palavras-chave" rules={[{ max: 255 }]}>
                    <Input placeholder="moda, camisetas, presentes" />
                  </Form.Item>
                  <Form.Item name="indexavel" label="Aparecer nos buscadores (Google)" extra="Desligue enquanto a loja estiver em construção." {...sw}>
                    <Switch />
                  </Form.Item>
                  <Form.Item name="googleAnalyticsId" label="Google Analytics (ID)" rules={[{ max: 30 }]}>
                    <Input placeholder="G-XXXXXXXXXX" />
                  </Form.Item>
                  <Form.Item name="metaPixelId" label="Meta Pixel (ID)" rules={[{ max: 30 }]}>
                    <Input />
                  </Form.Item>
                </>
              ),
            },
            {
              key: 'dominio',
              label: 'Domínio',
              children: (
                <Form.Item
                  name="dominioProprio"
                  label="Domínio próprio"
                  extra="Aponte o CNAME do seu domínio para a vitrine e informe aqui. Deixe vazio para usar só o endereço padrão."
                  rules={[{ pattern: /^$|^[a-z0-9]([a-z0-9.-]*[a-z0-9])?\.[a-z]{2,}$/i, message: 'Domínio inválido (ex.: www.minhaloja.com.br)' }]}
                >
                  <Input placeholder="www.minhaloja.com.br" />
                </Form.Item>
              ),
            },
            {
              key: 'retirada',
              label: 'Retirada na loja',
              children: (
                <>
                  <Form.Item name="retiradaAtiva" label="Oferecer retirada na loja" {...sw}>
                    <Switch />
                  </Form.Item>
                  <Form.Item name="retiradaEndereco" label="Endereço de retirada" rules={[{ max: 300 }]}>
                    <Input />
                  </Form.Item>
                  <Form.Item name="retiradaPrazoHoras" label="Pronto para retirada em (horas)">
                    <InputNumber min={0} max={720} />
                  </Form.Item>
                  <Form.Item name="retiradaInstrucoes" label="Instruções ao cliente" rules={[{ max: 300 }]}>
                    <Input.TextArea rows={2} />
                  </Form.Item>
                </>
              ),
            },
            {
              key: 'avaliacoes',
              label: 'Avaliações',
              children: (
                <Form.Item
                  name="avaliacaoExigeAprovacao"
                  label="Publicar avaliações só depois de aprovadas"
                  extra="Desligado, a avaliação aparece na loja na hora e você pode ocultar depois."
                  {...sw}
                >
                  <Switch />
                </Form.Item>
              ),
            },
            {
              key: 'email',
              label: 'E-mails',
              children: (
                <>
                  <Form.Item name="emailRemetenteNome" label="Nome do remetente" rules={[{ max: 80 }]}>
                    <Input placeholder="Minha Loja" />
                  </Form.Item>
                  <Form.Item name="emailResponderPara" label="Responder para" rules={[{ type: 'email' }]}>
                    <Input />
                  </Form.Item>
                  <Form.Item name="emailCopiaLojista" label="Receber aviso de novo pedido em" rules={[{ type: 'email' }]}>
                    <Input />
                  </Form.Item>
                  <Form.Item name="emailAssinatura" label="Assinatura dos e-mails" rules={[{ max: 500 }]}>
                    <Input.TextArea rows={3} />
                  </Form.Item>
                  <Form.Item name="emailAvisoNovoPedido" label="Avisar o lojista a cada novo pedido" {...sw}>
                    <Switch />
                  </Form.Item>
                  <Form.Item name="emailConfirmacaoCliente" label="Confirmação de pedido ao cliente" {...sw}>
                    <Switch />
                  </Form.Item>
                  <Form.Item name="emailEnvioCliente" label="Aviso de envio/rastreio ao cliente" {...sw}>
                    <Switch />
                  </Form.Item>
                  <Form.Item name="emailCarrinhoAbandonado" label="Lembrete de carrinho abandonado" {...sw}>
                    <Switch />
                  </Form.Item>
                </>
              ),
            },
          ]}
        />
        <Button type="primary" onClick={enviar} loading={salvar.isPending} disabled={!podeGerenciar}>
          Salvar configuração
        </Button>
      </Form>
    </Card>
  )
}

export default function ConfiguracoesLojaPage() {
  return (
    <LojaShell titulo="Configurações da loja" descricao="SEO, domínio, retirada e e-mails.">
      {(ctx) => (
        <>
          <Formulario {...ctx} />
          <ModelosEmailCard key={ctx.lojaId} {...ctx} />
          <HorariosCard key={`h${ctx.lojaId}`} {...ctx} />
          <EntregaCard key={`e${ctx.lojaId}`} {...ctx} />
        </>
      )}
    </LojaShell>
  )
}
