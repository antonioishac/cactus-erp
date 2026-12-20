import { useEffect, useMemo, useRef, useState } from 'react'
import { Button, Flex, Input, Modal, Tag, Typography, theme } from 'antd'
import type { InputRef } from 'antd'
import { SearchOutlined } from '@ant-design/icons'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '@features/auth/useAuth'
import { hasAnyAuthority } from '@features/auth/authority'
import { MODULE_NAV } from '@shared/ui/NavConfig'
import { buscarTelas, telasDe, type NavModulo, type TelaBuscavel } from '@shared/ui/navegacaoModelo'

const ATALHO = typeof navigator !== 'undefined' && /Mac|iPhone|iPad/.test(navigator.platform) ? '⌘ K' : 'Ctrl K'
const CHAVE_RECENTES = 'cactus.menu.recentes'

function lerRecentes(): string[] {
  try {
    return JSON.parse(localStorage.getItem(CHAVE_RECENTES) ?? '[]') as string[]
  } catch {
    return []
  }
}

/** Busca global de telas (Ctrl/Cmd+K): respeita as permissões do usuário e lembra as últimas telas abertas. */
export default function PaletaComandos({ compacto = false }: { compacto?: boolean }) {
  const { token } = theme.useToken()
  const { authorities } = useAuth()
  const navigate = useNavigate()
  const [aberta, setAberta] = useState(false)
  const [termo, setTermo] = useState('')
  const [indice, setIndice] = useState(0)
  const [recentes, setRecentes] = useState<string[]>(lerRecentes)
  const entrada = useRef<InputRef>(null)

  const telas = useMemo(() => {
    const modulos: NavModulo[] = MODULE_NAV.filter((m) =>
      hasAnyAuthority(authorities, m.requiredAuthorities),
    ).map((m) => ({
      key: m.key,
      label: m.label,
      path: m.path,
      requiredAuthorities: m.requiredAuthorities,
      children: m.children?.filter((c) => hasAnyAuthority(authorities, c.requiredAuthorities)),
    }))
    return telasDe(modulos)
  }, [authorities])

  const resultados: TelaBuscavel[] = useMemo(() => {
    if (termo.trim()) return buscarTelas(telas, termo)
    return recentes.flatMap((p) => telas.filter((t) => t.path === p))
  }, [termo, telas, recentes])

  useEffect(() => {
    const aoTeclar = (e: KeyboardEvent) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault()
        setTermo('')
        setIndice(0)
        setAberta(true)
      }
    }
    window.addEventListener('keydown', aoTeclar)
    return () => window.removeEventListener('keydown', aoTeclar)
  }, [])

  const ir = (tela: TelaBuscavel) => {
    const novos = [tela.path, ...recentes.filter((p) => p !== tela.path)].slice(0, 6)
    setRecentes(novos)
    localStorage.setItem(CHAVE_RECENTES, JSON.stringify(novos))
    setAberta(false)
    navigate(tela.path)
  }

  const aoTeclarNaBusca = (e: React.KeyboardEvent) => {
    if (e.key === 'ArrowDown') {
      e.preventDefault()
      setIndice((i) => Math.min(i + 1, resultados.length - 1))
    } else if (e.key === 'ArrowUp') {
      e.preventDefault()
      setIndice((i) => Math.max(i - 1, 0))
    } else if (e.key === 'Enter' && resultados[indice]) {
      ir(resultados[indice])
    }
  }

  return (
    <>
      {compacto ? (
        <Button type="text" icon={<SearchOutlined />} onClick={() => setAberta(true)} aria-label="Buscar telas" />
      ) : (
        <Button className="busca-global" icon={<SearchOutlined />} onClick={() => setAberta(true)} aria-label="Buscar telas (atalho Ctrl K)">
          <span style={{ color: token.colorTextTertiary, flex: 1, textAlign: 'start' }}>Buscar telas, relatórios, cadastros…</span>
          <Tag style={{ marginInlineStart: 12, marginInlineEnd: 0 }}>{ATALHO}</Tag>
        </Button>
      )}
      <Modal
        open={aberta}
        onCancel={() => setAberta(false)}
        footer={null}
        closable={false}
        destroyOnHidden
        width={560}
        afterOpenChange={(v) => v && entrada.current?.focus()}
      >
        <Input
          ref={entrada}
          size="large"
          prefix={<SearchOutlined />}
          placeholder="Para onde você quer ir? Ex.: conciliação, curva abc, clientes"
          value={termo}
          onChange={(e) => {
            setTermo(e.target.value)
            setIndice(0)
          }}
          onKeyDown={aoTeclarNaBusca}
          allowClear
        />
        <Typography.Text
          type="secondary"
          style={{ display: 'block', margin: '12px 4px 4px', fontSize: 12 }}
        >
          {termo.trim() ? `${resultados.length} resultado(s)` : 'Abertas recentemente'}
        </Typography.Text>
        <div role="listbox" style={{ maxHeight: 360, overflowY: 'auto' }}>
          {resultados.map((t, i) => (
            <Flex
              key={t.path}
              role="option"
              aria-selected={i === indice}
              justify="space-between"
              align="center"
              onMouseEnter={() => setIndice(i)}
              onClick={() => ir(t)}
              style={{
                padding: '8px 12px',
                borderRadius: token.borderRadius,
                cursor: 'pointer',
                background: i === indice ? token.colorPrimaryBg : undefined,
              }}
            >
              <span style={{ fontWeight: 500 }}>{t.titulo}</span>
              <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                {t.modulo}
              </Typography.Text>
            </Flex>
          ))}
          {resultados.length === 0 && (
            <Typography.Text
              type="secondary"
              style={{ display: 'block', padding: 16, textAlign: 'center' }}
            >
              {termo.trim() ? 'Nenhuma tela encontrada' : 'Digite para buscar em todos os módulos'}
            </Typography.Text>
          )}
        </div>
      </Modal>
    </>
  )
}
