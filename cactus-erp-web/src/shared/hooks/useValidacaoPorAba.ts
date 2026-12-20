import { useState } from 'react'
import type { FormInstance } from 'antd'

/**
 * Valida um formulário dividido em abas: se houver erro numa aba que não é a ativa, ela é aberta
 * e o campo com erro recebe foco (sem isso, "Salvar" parecia não fazer nada).
 * As abas com campos precisam de `forceRender: true` para que seus campos sejam registrados e validados
 * mesmo sem terem sido visitadas.
 */
export function useValidacaoPorAba<T>(form: FormInstance<T>, abaInicial: string) {
  const [abaAtiva, setAbaAtiva] = useState(abaInicial)

  /** Devolve os valores validados, ou `null` quando há erro (já sinalizado na tela). */
  async function validar(): Promise<T | null> {
    try {
      return await form.validateFields()
    } catch {
      // Espera o React pintar os erros e procura a primeira aba (role=tabpanel) que contém um.
      setTimeout(() => {
        const painel = document.querySelector('.ant-form-item-has-error')?.closest('[role="tabpanel"]')
        const chave = painel?.id.split('-panel-')[1]
        if (chave) setAbaAtiva(chave)
        setTimeout(() => form.scrollToField(form.getFieldsError().find((f) => f.errors.length)?.name ?? []), 100)
      }, 0)
      return null
    }
  }

  return { abaAtiva, setAbaAtiva, validar }
}
