import { Breadcrumb } from 'antd'
import { useLocation } from 'react-router-dom'
import { MODULE_NAV } from '@shared/ui/NavConfig'
import { trilha } from '@shared/ui/navegacaoModelo'

/** Trilha "Módulo › Tela" no cabeçalho, derivada do menu (fonte única de rotas). */
export default function Trilha() {
  const { pathname } = useLocation()
  const partes = trilha(MODULE_NAV, pathname)
  if (partes.length === 0) return <span />
  return <Breadcrumb items={partes.map((title) => ({ title }))} />
}
