import { theme, type ThemeConfig } from 'antd'

/**
 * Paleta da marca Cactus Digital 2.0 (2026-12-17, cubos esmeralda com o módulo
 * verde-limão): esmeraldas do símbolo sobre um verde-floresta profundo. Claro/escuro/sistema via `buildCactusTheme`
 * (preferência em `themeStore.ts`). O Sider é verde-floresta nos dois modos.
 *
 * Contraste (WCAG AA): branco sobre `CACTUS_GREEN` (#047857) dá ~5,5:1; no modo
 * escuro o primário é o verde mais vivo (`CACTUS_GREEN_VIVO`) com texto escuro
 * no botão (~6:1), e links usam o verde claro.
 */
export const CACTUS_FOREST = '#065F46' // verde-floresta do logotipo
export const CACTUS_DARK = '#062A1F' // fundo profundo (Sider, painel de marca)
export const CACTUS_GREEN = '#047857' // verde principal (botões, links no claro)
export const CACTUS_GREEN_VIVO = '#10B981' // destaque no escuro
export const CACTUS_GREEN_CLARO = '#6EE7B7' // detalhes/ênfase sobre fundo escuro
export const CACTUS_LIMAO = '#A3E635' // módulo final do símbolo: use só como acento pontual
export const CACTUS_PAPEL = '#F2F8F5' // fundo claro da marca

const fonte = "'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif"

const baseToken: ThemeConfig['token'] = {
  colorPrimary: CACTUS_GREEN,
  colorLink: CACTUS_GREEN,
  colorInfo: CACTUS_GREEN,
  colorSuccess: CACTUS_GREEN_VIVO,
  borderRadius: 6,
  fontFamily: fonte,
}

/** Menu escuro do Sider (o mesmo nos dois modos). */
const menuSider: NonNullable<ThemeConfig['components']>['Menu'] = {
  darkItemBg: CACTUS_DARK,
  darkSubMenuItemBg: CACTUS_DARK,
  darkItemSelectedBg: CACTUS_GREEN,
  darkItemSelectedColor: '#ffffff',
  darkItemHoverBg: 'rgba(110,231,183,0.14)',
  darkItemColor: 'rgba(245,247,242,0.78)',
  darkItemHoverColor: '#ffffff',
  // `subMenuItemSelectedColor` é sobrescrito pelo antd no tema escuro; o título do
  // item pai com filho ativo é ajustado em `src/index.css` (.ant-menu-submenu-selected).
}

/**
 * Tema do Ant Design por modo resolvido. No escuro usa `darkAlgorithm` + superfícies
 * em tons de verde-floresta; a marca permanece reconhecível nos dois modos.
 */
export function buildCactusTheme(resolved: 'light' | 'dark'): ThemeConfig {
  const dark = resolved === 'dark'
  return {
    ...cactusTheme,
    algorithm: dark ? theme.darkAlgorithm : theme.defaultAlgorithm,
    token: {
      ...baseToken,
      ...(dark
        ? {
            colorPrimary: CACTUS_GREEN_VIVO,
            colorLink: CACTUS_GREEN_CLARO,
            colorInfo: CACTUS_GREEN_CLARO,
            colorBgBase: '#0A1B13',
            colorBgContainer: '#0F2A1E',
            colorBgElevated: '#143426',
            colorBgLayout: '#05201A',
          }
        : {}),
    },
    components: {
      ...cactusTheme.components,
      Button: { primaryColor: dark ? '#06140D' : '#ffffff' },
      Layout: {
        ...cactusTheme.components?.Layout,
        headerBg: dark ? '#0F2A1E' : '#ffffff',
        bodyBg: dark ? '#05201A' : CACTUS_PAPEL,
      },
    },
  }
}

export const cactusTheme: ThemeConfig = {
  token: baseToken,
  components: {
    Button: { primaryColor: '#ffffff' },
    Layout: {
      siderBg: CACTUS_DARK,
      headerBg: '#ffffff',
      bodyBg: CACTUS_PAPEL,
      // Sem isso o antd usa triggerBg azul-marinho (#002140) no botão de recolher.
      triggerBg: CACTUS_DARK,
      triggerColor: CACTUS_GREEN_CLARO,
    },
    Menu: menuSider,
    Table: {
      cellPaddingBlock: 8,
      headerBg: '#EEF2EA',
    },
  },
}
