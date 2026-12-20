import { Button, Typography } from 'antd'
import { Link } from 'react-router-dom'
import Logo from '@shared/ui/Logo'
import { useThemeStore } from '@app/theme/themeStore'

/** 404 com a identidade da marca (o `Result` padrão do antd traz uma ilustração genérica fora do tema). */
export default function NotFoundPage() {
  const escuro = useThemeStore((s) => s.resolved) === 'dark'
  return (
    <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', textAlign: 'center', padding: '56px 16px', gap: 12 }}>
      <Logo variante="simbolo" fundo={escuro ? 'escuro' : 'claro'} altura={72} />
      <Typography.Text
        style={{ fontSize: 72, fontWeight: 800, lineHeight: 1, letterSpacing: -2, color: escuro ? '#6EE7B7' : '#047857' }}
      >
        404
      </Typography.Text>
      <Typography.Title level={4} style={{ margin: 0 }}>
        Página não encontrada
      </Typography.Title>
      <Typography.Text type="secondary">O endereço não existe ou você não tem acesso a ele.</Typography.Text>
      <Link to="/">
        <Button type="primary" size="large" style={{ marginTop: 8 }}>
          Voltar ao início
        </Button>
      </Link>
    </div>
  )
}
