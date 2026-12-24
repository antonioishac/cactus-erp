import { useState } from 'react'
import AsyncSelect from '@shared/ui/AsyncSelect'
import { useProdutoResumo } from '@shared/hooks/useProdutoResumo'
import { useBuscaProdutos } from './queries'

interface ProdutoSelectProps {
  id?: string
  value?: number
  onChange?: (valor: number) => void
  disabled?: boolean
  placeholder?: string
}

export default function ProdutoSelect(props: ProdutoSelectProps) {
  const [termo, setTermo] = useState<string | undefined>(undefined)
  const { data, isLoading } = useBuscaProdutos(termo)
  const { data: atual } = useProdutoResumo(props.value)

  return (
    <AsyncSelect
      {...props}
      style={{ width: '100%' }}
      opcoes={data}
      carregando={isLoading}
      termo={termo}
      onTermoChange={setTermo}
      labelValorAtual={atual ? `${atual.codigoInterno} — ${atual.nome}` : undefined}
      toOption={(p) => ({
        value: p.id,
        label: `${p.codigoInterno} — ${p.nome}${p.produtoUnidadeSigla ? ` (${p.produtoUnidadeSigla})` : ''}`,
      })}
    />
  )
}
