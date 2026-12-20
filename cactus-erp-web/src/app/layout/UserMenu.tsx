import { useState } from 'react'
import { Avatar, Dropdown, Flex, Typography } from 'antd'
import { KeyOutlined, LogoutOutlined, MobileOutlined } from '@ant-design/icons'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '@features/auth/useAuth'
import { CACTUS_GREEN } from '@app/theme/antdTheme'
import MinhaSenhaModal from './MinhaSenhaModal'

const { Text } = Typography

function iniciais(login: string | null | undefined) {
  const partes = (login ?? '').split(/[\s._@-]+/).filter(Boolean)
  return ((partes[0]?.[0] ?? '?') + (partes[1]?.[0] ?? '')).toUpperCase()
}

export default function UserMenu({ compacto = false }: { compacto?: boolean }) {
  const { login, empresaAtivaId, signOut } = useAuth()
  const navigate = useNavigate()
  const [trocandoSenha, setTrocandoSenha] = useState(false)

  return (
    <>
      <Dropdown
        trigger={['click']}
        menu={{
          items: [
            {
              key: 'info',
              disabled: true,
              label: (
                <Flex vertical>
                  <Text strong>{login ?? '—'}</Text>
                  <Text type="secondary" style={{ fontSize: 12 }}>
                    Empresa ativa: {empresaAtivaId ?? '—'}
                  </Text>
                </Flex>
              ),
            },
            { type: 'divider' },
            {
              key: 'celular',
              label: 'Painel no celular',
              icon: <MobileOutlined />,
              onClick: () => navigate('/m'),
            },
            {
              key: 'senha',
              label: 'Alterar minha senha',
              icon: <KeyOutlined />,
              onClick: () => setTrocandoSenha(true),
            },
            {
              key: 'sair',
              label: 'Sair',
              icon: <LogoutOutlined />,
              danger: true,
              onClick: () => signOut(),
            },
          ],
        }}
      >
        <button type="button" className="usuario-menu" aria-label={`Menu do usuário ${login ?? ''}`}>
          <Avatar style={{ background: CACTUS_GREEN, color: '#fff', fontWeight: 700 }}>{iniciais(login)}</Avatar>
          {!compacto && (
            <Text style={{ maxWidth: 160 }} ellipsis>
              {login ?? '...'}
            </Text>
          )}
        </button>
      </Dropdown>
      <MinhaSenhaModal open={trocandoSenha} onClose={() => setTrocandoSenha(false)} />
    </>
  )
}
