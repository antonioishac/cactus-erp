// Service worker do Cactus ERP: guarda o app (telas, sem dados) para abrir sem rede, e recebe Web Push.
// A lista e a versão são preenchidas no build (vite.config.ts); em desenvolvimento ficam vazias.
// Só o que está na lista é guardado, e só na instalação: resposta de API nunca entra no cache.
const VERSAO = 'dev'
const ARQUIVOS = []
const PREFIXO = 'cactus-shell-'
const CACHE = PREFIXO + VERSAO

async function guardar() {
  if (!ARQUIVOS.length) return
  const cache = await caches.open(CACHE)
  await Promise.all(
    ARQUIVOS.map(async (url) => {
      const resposta = await fetch(url, { cache: 'reload' })
      // o servidor devolve index.html para arquivo que não existe (deploy pela metade): não guardar
      const html = (resposta.headers.get('content-type') || '').includes('text/html')
      if (!resposta.ok || (html && url !== '/index.html')) throw new Error('Falha ao guardar ' + url)
      await cache.put(url, resposta)
    }),
  )
}

// Sem skipWaiting: a versão nova só assume quando as abas da anterior fecharem, para não
// misturar arquivos de duas versões numa tela aberta.
self.addEventListener('install', (evento) => evento.waitUntil(guardar()))

self.addEventListener('activate', (evento) =>
  evento.waitUntil(
    caches
      .keys()
      .then((nomes) => Promise.all(nomes.filter((n) => n.startsWith(PREFIXO) && n !== CACHE).map((n) => caches.delete(n))))
      .then(() => self.clients.claim()),
  ),
)

self.addEventListener('fetch', (evento) => {
  const pedido = evento.request
  const url = new URL(pedido.url)
  if (!ARQUIVOS.length || pedido.method !== 'GET' || url.origin !== self.location.origin) return
  if (pedido.headers.has('authorization')) return

  if (pedido.mode === 'navigate') {
    // com rede, sempre o index.html do servidor; sem rede, o guardado
    evento.respondWith(
      fetch(pedido).catch(async () => (await caches.match('/index.html', { cacheName: CACHE })) || Response.error()),
    )
  } else if (ARQUIVOS.includes(url.pathname) && !url.search) {
    evento.respondWith(caches.match(url.pathname, { cacheName: CACHE }).then((r) => r || fetch(pedido)))
  }
})

self.addEventListener('push', (evento) => {
  let dados = {}
  try {
    dados = evento.data ? evento.data.json() : {}
  } catch {
    dados = { corpo: evento.data ? evento.data.text() : '' }
  }
  evento.waitUntil(
    self.registration.showNotification(dados.titulo || 'Cactus ERP', {
      body: dados.corpo || '',
      icon: '/icon-192.png',
      badge: '/favicon-48.png',
      tag: 'cactus-alertas', // uma só notificação: a nova substitui a anterior
      data: { url: dados.url || '/' },
    }),
  )
})

self.addEventListener('notificationclick', (evento) => {
  evento.notification.close()
  const url = (evento.notification.data && evento.notification.data.url) || '/'
  evento.waitUntil(
    self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then((janelas) => {
      const aberta = janelas.find((j) => 'focus' in j)
      return aberta ? aberta.focus() : self.clients.openWindow(url)
    }),
  )
})
