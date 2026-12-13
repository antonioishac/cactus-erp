import { Flex, Layout, theme } from 'antd'
import CompanySwitcher from './CompanySwitcher'
import ThemeToggle from './ThemeToggle'
import UserMenu from './UserMenu'

const { Header } = Layout

export default function AppHeader() {
  const { token } = theme.useToken()
  return (
    <Header
      style={{
        background: token.colorBgContainer,
        padding: '0 24px',
        borderBottom: `1px solid ${token.colorBorderSecondary}`,
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'flex-end',
      }}
    >
      <Flex align="center" gap={16}>
        <ThemeToggle />
        <CompanySwitcher />
        <UserMenu />
      </Flex>
    </Header>
  )
}
