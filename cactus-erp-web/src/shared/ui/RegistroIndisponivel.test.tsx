import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import { ApiError } from '@shared/api/problemDetail'
import RegistroIndisponivel from './RegistroIndisponivel'

function mostrar(erro: unknown) {
  render(
    <MemoryRouter>
      <RegistroIndisponivel erro={erro} voltarPara="/" />
    </MemoryRouter>,
  )
}

describe('RegistroIndisponivel', () => {
  it('mostra "não encontrado" no 404', () => {
    mostrar(new ApiError({ status: 404, codigo: 'X', message: 'm', kind: 'notFound' }))
    expect(screen.getByText('Registro não encontrado')).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Voltar' })).toBeTruthy()
  })

  it('mostra erro genérico com a mensagem nas outras falhas', () => {
    mostrar(new ApiError({ status: 500, codigo: 'X', message: 'Falhou', kind: 'unknown' }))
    expect(screen.getByText('Não foi possível carregar o registro')).toBeTruthy()
    expect(screen.getByText('Falhou')).toBeTruthy()
  })
})
