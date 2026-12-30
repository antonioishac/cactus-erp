import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Empty, Flex, Segmented, theme } from 'antd'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import CompanySwitcher from '@app/layout/CompanySwitcher'
import { useThemeStore } from '@app/theme/themeStore'
import Logo from '@shared/ui/Logo'
import AlertasTab from './AlertasTab'
import ContagemTab from './ContagemTab'
import EntradaNotaTab from './EntradaNotaTab'
import EstoqueTab from './EstoqueTab'
import FinanceiroTab from './FinanceiroTab'
import EstoqueBaixoTab from './EstoqueBaixoTab'
import InicioTab from './InicioTab'
import MaisVendidosTab from './MaisVendidosTab'
import SeparacaoTab from './SeparacaoTab'
import TarefasTab from './TarefasTab'
import { useSincronizarContagem } from './useSincronizarContagem'

const ABAS = [
  { value: 'hoje', label: 'Início', authorities: ['BI_CONSULTAR', 'ESTOQUE_CONSULTAR'], Conteudo: InicioTab },
  { value: 'repor', label: 'Repor', authorities: ['ESTOQUE_CONSULTAR'], Conteudo: EstoqueBaixoTab },
  { value: 'tarefas', label: 'Tarefas', authorities: ['ESTOQUE_CONSULTAR', 'COMPRAS_RECEBER'], Conteudo: TarefasTab },
  { value: 'entrada', label: 'Entrada', authorities: ['COMPRAS_RECEBER'], Conteudo: EntradaNotaTab },
  { value: 'contagem', label: 'Contagem', authorities: ['ESTOQUE_INVENTARIO_GERENCIAR', 'ESTOQUE_INVENTARIO_CONTAR'], Conteudo: ContagemTab },
  { value: 'separacao', label: 'Separação', authorities: ['VENDAS_VENDER'], Conteudo: SeparacaoTab },
  { value: 'estoque', label: 'Consulta', authorities: ['ESTOQUE_CONSULTAR'], Conteudo: EstoqueTab },
  { value: 'vendidos', label: 'Vendidos', authorities: ['BI_CONSULTAR'], Conteudo: MaisVendidosTab },
  { value: 'financeiro', label: 'Financeiro', authorities: ['FINANCEIRO_CONSULTAR', 'CAIXA_CONSULTAR'], Conteudo: FinanceiroTab },
  { value: 'alertas', label: 'Alertas', authorities: ['FINANCEIRO_CONSULTAR', 'ESTOQUE_CONSULTAR'], Conteudo: AlertasTab },
]

/** Acompanhamento e decisões pelo celular. Fora do layout do ERP: sem menu lateral. */
export default function MobilePage() {
  const { authorities } = useAuth()
  const { token } = theme.useToken()
  const escuro = useThemeStore((s) => s.resolved) === 'dark'
  const abas = ABAS.filter((a) => a.authorities.some((x) => hasAuthority(authorities, x)))
  const [aba, setAba] = useState<string | undefined>(undefined)
  useSincronizarContagem() // envia contagens guardadas sem rede, em qualquer aba
  const ativa = abas.find((a) => a.value === aba) ?? abas.find((a) => a.value === 'hoje') ?? abas[0]

  return (
    <Flex vertical gap={12} style={{ maxWidth: 560, margin: '0 auto', padding: 12, minHeight: '100vh' }}>
      <Flex justify="space-between" align="center" gap={8}>
        <Logo altura={30} fundo={escuro ? 'escuro' : 'claro'} />
        <CompanySwitcher />
      </Flex>
      {ativa ? (
        <>
          <div style={{ position: 'sticky', top: 0, zIndex: 1, background: token.colorBgLayout, paddingBlock: 4, overflowX: 'auto' }}>
            <Segmented style={{ minWidth: 'max-content' }} value={ativa.value} onChange={setAba} options={abas.map((a) => ({ value: a.value, label: a.label }))} />
          </div>
          <ativa.Conteudo irPara={setAba} />
        </>
      ) : (
        <Empty description="Seu usuário não tem acesso a nenhum painel do celular." />
      )}
      <Link to="/" style={{ textAlign: 'center', paddingBlock: 8 }}>
        Abrir o ERP completo
      </Link>
    </Flex>
  )
}
