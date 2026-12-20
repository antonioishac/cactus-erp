import { Button, Flex, Layout, theme } from 'antd'
import { MenuOutlined } from '@ant-design/icons'
import CompanySwitcher from './CompanySwitcher'
import CentralAlertas from './CentralAlertas'
import ThemeToggle from './ThemeToggle'
import UserMenu from './UserMenu'
import PaletaComandos from './PaletaComandos'
import Trilha from './Trilha'

const { Header } = Layout

interface Props {
  /** Celular/tablet: botão de menu, busca só com ícone e itens secundários escondidos. */
  compacto?: boolean
  aoAbrirMenu?: () => void
}

/** Cabeçalho fixo no topo (continua visível ao rolar), com leve transparência sobre o conteúdo. */
export default function AppHeader({ compacto = false, aoAbrirMenu }: Props) {
  const { token } = theme.useToken()
  return (
    <Header
      className="app-header"
      style={{
        background: token.colorBgContainer,
        borderBottom: `1px solid ${token.colorBorderSecondary}`,
        padding: compacto ? '0 12px' : '0 24px',
        gap: compacto ? 8 : 16,
      }}
    >
      <Flex align="center" gap={12} style={{ minWidth: 0, flex: 1 }}>
        {compacto && (
          <Button type="text" icon={<MenuOutlined />} onClick={aoAbrirMenu} aria-label="Abrir menu de navegação" />
        )}
        {!compacto && <Trilha />}
      </Flex>
      <Flex align="center" gap={compacto ? 8 : 16} style={{ flexShrink: 0 }}>
        <PaletaComandos compacto={compacto} />
        <CentralAlertas />
        {!compacto && <ThemeToggle />}
        <CompanySwitcher compacto={compacto} />
        <UserMenu compacto={compacto} />
      </Flex>
    </Header>
  )
}
