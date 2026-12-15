import { Suspense } from 'react'
import { Flex, Layout, Spin } from 'antd'
import { Outlet } from 'react-router-dom'
import AppSider from './AppSider'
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
  return (
    <Layout style={{ minHeight: '100vh' }}>
      <AppSider />
      <Layout>
        <AppHeader />
        <Content style={{ margin: 24 }}>
          <Suspense fallback={<RouteFallback />}>
            <Outlet />
          </Suspense>
        </Content>
      </Layout>
      <MinhaSenhaModal open={me?.senhaProvisoria === true} obrigatorio onClose={() => undefined} />
    </Layout>
  )
}
