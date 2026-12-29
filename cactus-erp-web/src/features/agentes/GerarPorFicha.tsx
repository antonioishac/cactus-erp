import { useState } from 'react'
import { Button, Select, Space } from 'antd'
import { useAuth } from '@features/auth/useAuth'
import { usePerfis } from '@features/producao/queries'

/** Escolhe o perfil de preço e gera sugestões com o custo das fichas técnicas. */
export function GerarPorFicha({ carregando, onGerar }: { carregando: boolean; onGerar: (perfilId: number) => void }) {
  const { empresaAtivaId } = useAuth()
  const { data: perfis } = usePerfis(empresaAtivaId)
  const [perfilId, setPerfilId] = useState<number>()

  return (
    <Space.Compact>
      <Select<number>
        placeholder="Perfil de preço"
        style={{ width: 220 }}
        value={perfilId}
        onChange={setPerfilId}
        options={(perfis ?? []).filter((p) => p.situacao === 'ATIVO').map((p) => ({ value: p.id, label: p.nome }))}
      />
      <Button disabled={perfilId === undefined} loading={carregando} onClick={() => perfilId !== undefined && onGerar(perfilId)}>
        Gerar pelas fichas
      </Button>
    </Space.Compact>
  )
}
