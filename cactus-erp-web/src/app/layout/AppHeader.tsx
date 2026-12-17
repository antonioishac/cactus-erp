import { Flex, Layout, theme } from 'antd'
import CompanySwitcher from './CompanySwitcher'
import CentralAlertas from './CentralAlertas'
import ThemeToggle from './ThemeToggle'
import UserMenu from './UserMenu'
import PaletaComandos from './PaletaComandos'
import Trilha from './Trilha'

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
        justifyContent: 'space-between',
      }}
    >
      <Trilha />
      <Flex align="center" gap={16}>
        <PaletaComandos />
        <CentralAlertas />
        <ThemeToggle />
        <CompanySwitcher />
        <UserMenu />
      </Flex>
    </Header>
  )
}
