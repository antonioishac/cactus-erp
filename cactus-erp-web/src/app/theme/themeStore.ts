import { create } from 'zustand'
import {
  parseThemeMode,
  resolveTheme,
  THEME_STORAGE_KEY,
  type ResolvedTheme,
  type ThemeMode,
} from './themeMode'

const DARK_QUERY = '(prefers-color-scheme: dark)'

function systemPrefersDark(): boolean {
  return typeof window !== 'undefined' && typeof window.matchMedia === 'function'
    ? window.matchMedia(DARK_QUERY).matches
    : false
}

function lerModoSalvo(): ThemeMode {
  try {
    return parseThemeMode(window.localStorage.getItem(THEME_STORAGE_KEY))
  } catch {
    return parseThemeMode(null)
  }
}

/** Reflete o tema resolvido no <html> (CSS vars/color-scheme) e no theme-color da aba. */
function aplicarNoDocumento(resolved: ResolvedTheme) {
  const raiz = document.documentElement
  raiz.dataset.theme = resolved
  raiz.style.colorScheme = resolved
  document
    .querySelector('meta[name="theme-color"]')
    ?.setAttribute('content', resolved === 'dark' ? '#08150F' : '#0B2219')
}

interface ThemeState {
  mode: ThemeMode
  resolved: ResolvedTheme
  setMode: (mode: ThemeMode) => void
}

export const useThemeStore = create<ThemeState>((set) => {
  const mode = lerModoSalvo()
  return {
    mode,
    resolved: resolveTheme(mode, systemPrefersDark()),
    setMode: (novo) => {
      try {
        window.localStorage.setItem(THEME_STORAGE_KEY, novo)
      } catch {
        // storage indisponível (modo privado): a preferência vale só nesta sessão
      }
      const resolved = resolveTheme(novo, systemPrefersDark())
      aplicarNoDocumento(resolved)
      set({ mode: novo, resolved })
    },
  }
})

/** Chamar uma vez no boot: sincroniza o <html> e acompanha mudanças do SO no modo "system". */
export function iniciarTema(): () => void {
  const { mode } = useThemeStore.getState()
  aplicarNoDocumento(resolveTheme(mode, systemPrefersDark()))

  if (typeof window.matchMedia !== 'function') return () => undefined
  const consulta = window.matchMedia(DARK_QUERY)
  const aoMudar = () => {
    const atual = useThemeStore.getState().mode
    if (atual !== 'system') return
    const resolved = resolveTheme(atual, consulta.matches)
    aplicarNoDocumento(resolved)
    useThemeStore.setState({ resolved })
  }
  consulta.addEventListener('change', aoMudar)
  return () => consulta.removeEventListener('change', aoMudar)
}
