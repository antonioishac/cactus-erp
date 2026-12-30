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
export const CACTUS_DARK_FUNDO = '#05201A' // fim do degradê escuro (= fundo do modo escuro)
export const GRADIENTE_MARCA = 'linear-gradient(180deg, #062A1F 0%, #05201A 100%)'
export const CACTUS_DARK = '#062A1F' // fundo profundo (Sider, painel de marca)
export const CACTUS_GREEN = '#047857' // verde principal (botões, links no claro)
export const CACTUS_GREEN_VIVO = '#10B981' // destaque no escuro
export const CACTUS_GREEN_CLARO = '#6EE7B7' // detalhes/ênfase sobre fundo escuro
export const CACTUS_LIMAO = '#A3E635' // módulo final do símbolo: use só como acento pontual
export const CACTUS_PAPEL = '#F2F8F5' // fundo claro da marca

const fonte = "'Inter Variable', 'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif"
/** Títulos usam a mesma família do logotipo (Manrope). */
export const FONTE_TITULO = "'Manrope Variable', 'Manrope', 'Inter Variable', sans-serif"

const baseToken: ThemeConfig['token'] = {
  colorPrimary: CACTUS_GREEN,
  colorLink: CACTUS_GREEN,
  // Informação é azul (distinta de sucesso/marca): tags "em andamento" e alertas informativos não viram cinza-esverdeado.
  colorInfo: '#0369A1',
  colorSuccess: CACTUS_GREEN_VIVO,
  borderRadius: 10,
  borderRadiusLG: 16,
  borderRadiusSM: 8,
  controlHeight: 40,
  controlHeightLG: 46,
  fontSize: 14,
  fontFamily: fonte,
  colorTextHeading: '#0B2A20',
  // Textos de apoio com contraste AA (>= 4,5:1 sobre branco e sobre o papel #F2F8F5);
  // os padrões do antd (45%/65% de preto) ficavam abaixo disso.
  colorTextSecondary: '#44594F',
  colorTextTertiary: '#587065',
  colorTextDescription: '#587065',
  colorTextPlaceholder: '#657A70',
  colorTextQuaternary: '#7C9186',
  colorBorder: '#D3E3DA',
  colorBorderSecondary: '#E4EEE8',
  boxShadowSecondary: '0 12px 32px rgba(6,42,31,0.14)',
  motionDurationMid: '0.18s',
}

/** Menu escuro do Sider (o mesmo nos dois modos). */
const menuSider: NonNullable<ThemeConfig['components']>['Menu'] = {
  darkItemBg: 'transparent',
  darkSubMenuItemBg: 'transparent',
  darkItemSelectedBg: CACTUS_GREEN,
  darkItemSelectedColor: '#ffffff',
  darkItemHoverBg: 'rgba(110,231,183,0.14)',
  darkItemColor: 'rgba(245,247,242,0.78)',
  darkItemHoverColor: '#ffffff',
  itemHeight: 42,
  itemBorderRadius: 10,
  itemMarginInline: 10,
  itemMarginBlock: 3,
  groupTitleFontSize: 11,
  groupTitleColor: 'rgba(110,231,183,0.55)',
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
            colorInfo: '#38BDF8',
            // Tag roxa no escuro tinha contraste 3,4:1 (abaixo de 4,5:1).
            'purple-7': '#AB7AE0',
            purple7: '#AB7AE0',
            // Tags/alertas de erro no escuro ficavam com contraste 4.0:1 (abaixo de 4.5:1 do WCAG AA).
            colorError: '#FF7B72',
            colorErrorText: '#FF8F88',
            colorBgBase: '#0A1B13',
            colorBgContainer: '#0F2A1E',
            colorBgElevated: '#143426',
            colorBgLayout: '#05201A',
            colorBorder: '#25503C',
            colorBorderSecondary: '#1C3F2F',
            colorTextHeading: '#E6F4EC',
            colorTextSecondary: '#B3CEC0',
            colorTextTertiary: '#94B5A5',
            colorTextDescription: '#94B5A5',
            colorTextPlaceholder: '#7FA08F',
            colorTextQuaternary: '#6A8B7A',
          }
        : {}),
    },
    components: {
      ...cactusTheme.components,
      Button: { ...cactusTheme.components?.Button, primaryColor: dark ? '#06140D' : '#ffffff' },
      Table: {
        ...cactusTheme.components?.Table,
        headerBg: dark ? '#143426' : '#F3F8F5',
        headerColor: dark ? '#A7C9B8' : '#3F5A4E',
        rowHoverBg: dark ? '#143426' : '#F6FBF8',
        borderColor: dark ? '#1C3F2F' : '#E4EEE8',
      },
      ...(dark
        ? {
            Tabs: { ...cactusTheme.components?.Tabs, itemColor: '#9DBFAE', itemSelectedColor: CACTUS_GREEN_CLARO, itemHoverColor: CACTUS_GREEN_CLARO },
            Segmented: { ...cactusTheme.components?.Segmented, trackBg: '#143426', itemSelectedBg: '#25503C' },
          }
        : {}),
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
    Button: {
      primaryColor: '#ffffff',
      fontWeight: 600,
      primaryShadow: 'none',
      defaultShadow: 'none',
      dangerShadow: 'none',
    },
    Input: { activeShadow: '0 0 0 3px rgba(16,185,129,0.18)', paddingInline: 14 },
    InputNumber: { activeShadow: '0 0 0 3px rgba(16,185,129,0.18)', paddingInline: 14 },
    Select: { optionSelectedBg: 'rgba(16,185,129,0.12)', optionSelectedFontWeight: 600 },
    DatePicker: { activeShadow: '0 0 0 3px rgba(16,185,129,0.18)' },
    Card: { headerFontSize: 16, boxShadowTertiary: '0 1px 2px rgba(6,42,31,0.04), 0 8px 24px rgba(6,42,31,0.05)' },
    Tabs: {
      titleFontSize: 14,
      horizontalItemGutter: 32,
      horizontalItemPadding: '14px 2px',
      inkBarColor: CACTUS_GREEN_VIVO,
      itemSelectedColor: CACTUS_GREEN,
      itemHoverColor: CACTUS_GREEN,
      itemColor: '#4B6358',
    },
    Segmented: { trackBg: '#E9F2ED', itemSelectedBg: '#ffffff', trackPadding: 3 },
    Modal: { titleFontSize: 18 },
    Layout: {
      siderBg: '#062A1F',
      headerBg: '#ffffff',
      bodyBg: CACTUS_PAPEL,
      // Sem isso o antd usa triggerBg azul-marinho (#002140) no botão de recolher.
      triggerBg: CACTUS_DARK_FUNDO,
      triggerColor: CACTUS_GREEN_CLARO,
    },
    Menu: menuSider,
    Table: {
      cellPaddingBlock: 12,
      headerBg: '#F3F8F5',
      headerColor: '#3F5A4E',
      headerSplitColor: 'transparent',
      headerBorderRadius: 12,
      rowHoverBg: '#F6FBF8',
      borderColor: '#E4EEE8',
    },
  },
}
