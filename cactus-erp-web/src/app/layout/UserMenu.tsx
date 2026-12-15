import { useState } from 'react'
import { Avatar, Dropdown, Flex, Typography } from 'antd'
import { KeyOutlined, LogoutOutlined, MobileOutlined, UserOutlined } from '@ant-design/icons'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '@features/auth/useAuth'
import MinhaSenhaModal from './MinhaSenhaModal'

const { Text } = Typography

export default function UserMenu() {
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
        <Flex align="center" gap={8} style={{ cursor: 'pointer', padding: '0 8px' }}>
          <Avatar icon={<UserOutlined />} />
          <Text>{login ?? '...'}</Text>
        </Flex>
      </Dropdown>
      <MinhaSenhaModal open={trocandoSenha} onClose={() => setTrocandoSenha(false)} />
    </>
  )
}
