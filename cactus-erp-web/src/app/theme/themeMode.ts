/**
 * Lógica PURA de resolução do tema (sem DOM/React) — testável isoladamente.
 * `ThemeMode` é a preferência do usuário (inclui "system"); `ResolvedTheme` é o
 * que de fato é renderizado. O script inline do `index.html` duplica a mesma
 * regra (precisa rodar antes do bundle, pra evitar flash) — manter em sincronia.
 */
export type ThemeMode = 'light' | 'dark' | 'system'
export type ResolvedTheme = 'light' | 'dark'

export const THEME_STORAGE_KEY = 'cactus-erp:theme-mode'
export const DEFAULT_THEME_MODE: ThemeMode = 'system'

export function isThemeMode(valor: unknown): valor is ThemeMode {
  return valor === 'light' || valor === 'dark' || valor === 'system'
}

/** Valor lido do storage -> modo válido; qualquer lixo/ausência cai no padrão. */
export function parseThemeMode(bruto: string | null | undefined): ThemeMode {
  return isThemeMode(bruto) ? bruto : DEFAULT_THEME_MODE
}

export function resolveTheme(mode: ThemeMode, systemPrefersDark: boolean): ResolvedTheme {
  if (mode === 'system') return systemPrefersDark ? 'dark' : 'light'
  return mode
}

/** Ordem do ciclo usado por teclado/atalhos: claro -> escuro -> sistema. */
export function nextThemeMode(mode: ThemeMode): ThemeMode {
  if (mode === 'light') return 'dark'
  if (mode === 'dark') return 'system'
  return 'light'
}
