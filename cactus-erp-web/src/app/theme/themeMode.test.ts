import { describe, expect, it } from 'vitest'
import { nextThemeMode, parseThemeMode, resolveTheme } from './themeMode'

describe('themeMode', () => {
  it('resolve modo explícito ignorando a preferência do sistema', () => {
    expect(resolveTheme('light', true)).toBe('light')
    expect(resolveTheme('dark', false)).toBe('dark')
  })

  it('resolve "system" pela preferência do sistema', () => {
    expect(resolveTheme('system', true)).toBe('dark')
    expect(resolveTheme('system', false)).toBe('light')
  })

  it('parse do storage aceita só valores válidos, senão "system"', () => {
    expect(parseThemeMode('dark')).toBe('dark')
    expect(parseThemeMode('light')).toBe('light')
    expect(parseThemeMode('system')).toBe('system')
    expect(parseThemeMode('azul')).toBe('system')
    expect(parseThemeMode(null)).toBe('system')
    expect(parseThemeMode(undefined)).toBe('system')
  })

  it('cicla claro -> escuro -> sistema -> claro', () => {
    expect(nextThemeMode('light')).toBe('dark')
    expect(nextThemeMode('dark')).toBe('system')
    expect(nextThemeMode('system')).toBe('light')
  })
})
