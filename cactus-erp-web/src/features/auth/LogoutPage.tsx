import { useEffect, useRef, useState } from 'react'
import { Button, Flex, Spin, Typography } from 'antd'
import { authClient } from './authClient'
import { useAuthStore } from './authStore'

const { Title, Text } = Typography

/**
 * Destino do `post_logout_redirect_uri` do end-session do Authorization Server
 * (http://localhost:5173/logout). O servidor já encerrou a sessão dele; aqui limpamos o
 * estado local e seguimos direto para a tela de usuário e senha, sem pedir mais um clique.
 * `prompt=login` obriga o servidor a mostrar o formulário mesmo se ainda houver um cookie de
 * sessão dele no navegador (senão o login voltaria sozinho, sem pedir credenciais).
 */
export default function LogoutPage() {
  const reset = useAuthStore((s) => s.reset)
  const [falhou, setFalhou] = useState(false)
  const iniciou = useRef(false)

  useEffect(() => {
    if (iniciou.current) return // StrictMode roda o efeito duas vezes
    iniciou.current = true
    reset()
    authClient
      .removeUser()
      .catch(() => undefined)
      .then(() => authClient.signinRedirect({ prompt: 'login' }))
      .catch(() => setFalhou(true))
  }, [reset])

  return (
    <Flex align="center" justify="center" style={{ minHeight: '100vh', padding: 24 }}>
      <Flex vertical align="center" gap={16}>
        {falhou ? (
          <>
            <Title level={3}>Você saiu do sistema</Title>
            <Text type="secondary">Sua sessão foi encerrada com segurança.</Text>
            <Button type="primary" onClick={() => window.location.assign('/login')}>
              Entrar novamente
            </Button>
          </>
        ) : (
          <>
            <Spin size="large" />
            <Text type="secondary">Encerrando a sessão…</Text>
          </>
        )}
      </Flex>
    </Flex>
  )
}
