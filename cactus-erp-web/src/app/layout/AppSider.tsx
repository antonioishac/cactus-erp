import { useMemo, useState } from 'react'
import { Drawer, Flex, Layout, Menu } from 'antd'
import type { MenuProps } from 'antd'
import { HomeOutlined } from '@ant-design/icons'
import { useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '@features/auth/useAuth'
import { hasAnyAuthority } from '@features/auth/authority'
import { MODULE_NAV } from '@shared/ui/NavConfig'
import { agruparSecoes, repartirFilhos } from '@shared/ui/navegacaoModelo'
import Logo from '@shared/ui/Logo'
import { GRADIENTE_MARCA, CACTUS_GREEN_CLARO } from '@app/theme/antdTheme'

const { Sider } = Layout

interface ConteudoProps {
  collapsed: boolean
  /** Chamado depois de navegar (a gaveta do celular se fecha). */
  aoNavegar?: () => void
}

/** Logo + menu de navegação, compartilhado entre o Sider (desktop) e a gaveta (celular/tablet). */
function ConteudoNavegacao({ collapsed, aoNavegar }: ConteudoProps) {
  const [openKeys, setOpenKeys] = useState<{ pai?: string; keys: string[] } | null>(null)
  const { authorities } = useAuth()
  const location = useLocation()
  const navigate = useNavigate()

  // Só mostra o link do módulo (ou sub-item) se o usuário tiver ALGUMA das
  // autoridades relevantes — mesmo predicado usado pela guarda de rota
  // (RequireAuthority), ver features/auth/authority.ts. Sub-item sem nenhuma
  // autoridade visível também esconde o pai se ele não tiver mais nada pra
  // mostrar (evita "Cadastro Base" vazio, sem Clientes nem Fornecedores).
  const itensVisiveis = useMemo(
    () =>
      MODULE_NAV.filter((entry) => hasAnyAuthority(authorities, entry.requiredAuthorities)).map(
        (entry) => ({
          ...entry,
          children: entry.children?.filter((child) =>
            hasAnyAuthority(authorities, child.requiredAuthorities),
          ),
        }),
      ),
    [authorities],
  )

  const secoes = useMemo(() => agruparSecoes(itensVisiveis), [itensVisiveis])
  const items: MenuProps['items'] = [
    { key: '/', icon: <HomeOutlined />, label: 'Início' },
    ...secoes.map((secao) => ({
      type: 'group' as const,
      key: `secao-${secao.titulo}`,
      label: secao.titulo,
      children: secao.modulos.map((entry) => {
        if (!entry.children || entry.children.length === 0) {
          return { key: entry.path, icon: entry.icon, label: entry.label }
        }
        const partes = repartirFilhos(entry.key, entry.children)
        return {
          key: entry.path,
          icon: entry.icon,
          label: entry.label,
          children: partes.flatMap((parte, i) => {
            const itensParte = parte.filhos.map((c) => ({ key: c.path, label: c.label }))
            return parte.titulo
              ? [{ type: 'group' as const, key: `${entry.key}-g${i}`, label: parte.titulo, children: itensParte }]
              : itensParte
          }),
        }
      }),
    })),
  ]

  // Chave selecionada: o path mais ESPECÍFICO que bate com a URL atual (evita
  // destacar só "Cadastro Base" quando na verdade está em "Clientes").
  const todasAsChaves = itensVisiveis.flatMap((entry) => [
    entry.path,
    ...(entry.children?.map((c) => c.path) ?? []),
  ])
  const selectedKey =
    todasAsChaves
      .filter((key) => location.pathname.startsWith(key))
      .sort((a, b) => b.length - a.length)[0] ?? '/'
  const paiAberto = itensVisiveis.find((entry) =>
    entry.children?.some((c) => c.path === selectedKey),
  )?.path

  return (
    <>
      <div
        style={{
          display: 'flex',
          alignItems: 'center',
          justifyContent: collapsed ? 'center' : 'flex-start',
          gap: 12,
          padding: '16px 16px',
          background: 'transparent',
          borderBottom: '1px solid rgba(255,255,255,0.08)',
        }}
      >
        {collapsed ? (
          <Logo variante="simbolo" fundo="escuro" altura={40} />
        ) : (
          <Flex align="center" gap={10}>
            <Logo fundo="escuro" altura={46} style={{ marginLeft: -6 }} />
            <span
              style={{
                color: CACTUS_GREEN_CLARO,
                fontWeight: 700,
                fontSize: 12,
                letterSpacing: 1.5,
              }}
            >
              ERP
            </span>
          </Flex>
        )}
      </div>
      <Menu
        theme="dark"
        mode="inline"
        selectedKeys={[selectedKey]}
        openKeys={openKeys && openKeys.pai === paiAberto ? openKeys.keys : paiAberto ? [paiAberto] : []}
        onOpenChange={(keys) => setOpenKeys({ pai: paiAberto, keys: keys.slice(-1) })}
        items={items}
        onClick={({ key }) => {
          navigate(key)
          aoNavegar?.()
        }}
        style={{ paddingBottom: 56 }}
      />
    </>
  )
}

/** Menu fixo da lateral (>= 992px): fica parado enquanto a página rola e rola por dentro se o menu for maior que a tela. */
export default function AppSider() {
  const [collapsed, setCollapsed] = useState(() => localStorage.getItem('cactus.menu.recolhido') === '1')
  return (
    <Sider
      collapsible
      collapsed={collapsed}
      onCollapse={(v) => {
        setCollapsed(v)
        localStorage.setItem('cactus.menu.recolhido', v ? '1' : '0')
      }}
      width={260}
      theme="dark"
      aria-label="Navegação principal"
      style={{ background: GRADIENTE_MARCA, position: 'sticky', top: 0, height: '100vh', overflow: 'auto', alignSelf: 'flex-start' }}
    >
      <ConteudoNavegacao collapsed={collapsed} />
    </Sider>
  )
}

/** Mesmo menu numa gaveta, para celular e tablet (< 992px), aberta pelo botão do cabeçalho. */
export function GavetaNavegacao({ aberta, aoFechar }: { aberta: boolean; aoFechar: () => void }) {
  return (
    <Drawer
      open={aberta}
      onClose={aoFechar}
      placement="left"
      size={288}
      closable={false}
      styles={{ body: { padding: 0, background: GRADIENTE_MARCA }, header: { display: 'none' } }}
      aria-label="Navegação principal"
    >
      <ConteudoNavegacao collapsed={false} aoNavegar={aoFechar} />
    </Drawer>
  )
}
