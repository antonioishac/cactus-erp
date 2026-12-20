import { Suspense, useState } from 'react'
import { Flex, Grid, Layout, Spin } from 'antd'
import { Outlet } from 'react-router-dom'
import AppSider, { GavetaNavegacao } from './AppSider'
import AppHeader from './AppHeader'
import MinhaSenhaModal from './MinhaSenhaModal'
import { useMe } from '@features/auth/queries'

const { Content } = Layout

/** Fallback enquanto o chunk da página (React.lazy) é baixado. */
function RouteFallback() {
  return (
    <Flex align="center" justify="center" style={{ minHeight: 320 }}>
      <Spin size="large" />
    </Flex>
  )
}

export default function AppLayout() {
  const { data: me } = useMe()
  const telas = Grid.useBreakpoint()
  const compacto = telas.lg === false // < 992px: o menu vira gaveta
  const [gaveta, setGaveta] = useState(false)
  return (
    <Layout style={{ minHeight: '100vh' }}>
      <a className="pular-conteudo" href="#conteudo-principal">
        Pular para o conteúdo
      </a>
      {compacto ? <GavetaNavegacao aberta={gaveta} aoFechar={() => setGaveta(false)} /> : <AppSider />}
      <Layout style={{ minWidth: 0 }}>
        <AppHeader compacto={compacto} aoAbrirMenu={() => setGaveta(true)} />
        <Content id="conteudo-principal" tabIndex={-1} className="conteudo-principal">
          <Suspense fallback={<RouteFallback />}>
            <Outlet />
          </Suspense>
        </Content>
      </Layout>
      <MinhaSenhaModal open={me?.senhaProvisoria === true} obrigatorio onClose={() => undefined} />
    </Layout>
  )
}
