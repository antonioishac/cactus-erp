import { Segmented } from 'antd'
import { DesktopOutlined, MoonOutlined, SunOutlined } from '@ant-design/icons'
import { useThemeStore } from '@app/theme/themeStore'
import type { ThemeMode } from '@app/theme/themeMode'

const OPCOES: { value: ThemeMode; titulo: string; icone: React.ReactNode }[] = [
  { value: 'light', titulo: 'Tema claro', icone: <SunOutlined /> },
  { value: 'dark', titulo: 'Tema escuro', icone: <MoonOutlined /> },
  { value: 'system', titulo: 'Seguir o tema do sistema', icone: <DesktopOutlined /> },
]

/** Alternância claro/escuro/sistema — cada opção tem nome acessível (aria-label + title). */
export default function ThemeToggle() {
  const mode = useThemeStore((s) => s.mode)
  const setMode = useThemeStore((s) => s.setMode)

  return (
    <Segmented<ThemeMode>
      size="small"
      aria-label="Tema da interface"
      value={mode}
      onChange={setMode}
      options={OPCOES.map((o) => ({
        value: o.value,
        label: (
          <span role="img" aria-label={o.titulo} title={o.titulo}>
            {o.icone}
          </span>
        ),
      }))}
    />
  )
}
