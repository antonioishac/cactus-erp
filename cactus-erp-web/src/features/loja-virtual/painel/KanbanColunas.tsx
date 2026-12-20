import type { ReactNode } from 'react'
import { Badge, Empty, Flex, Typography, theme } from 'antd'
import { DndContext, PointerSensor, useDraggable, useDroppable, useSensor, useSensors, type DragEndEvent } from '@dnd-kit/core'

const { Text } = Typography

export interface ColunaKanban<T> {
  id: string
  titulo: string
  cor: string
  itens: T[]
}

interface Props<T> {
  colunas: ColunaKanban<T>[]
  idDe: (item: T) => number
  renderCartao: (item: T, coluna: ColunaKanban<T>) => ReactNode
  /** Chamado ao soltar um cartão em outra coluna. */
  onMover: (item: T, de: string, para: string) => void
  podeArrastar: boolean
  vazio?: string
}

function Cartao<T>({ item, id, de, podeArrastar, children }: { item: T; id: number; de: string; podeArrastar: boolean; children: ReactNode }) {
  const { attributes, listeners, setNodeRef, transform, isDragging } = useDraggable({
    id: `cartao-${id}`,
    data: { item, de },
    disabled: !podeArrastar,
  })
  return (
    <div
      ref={setNodeRef}
      style={{
        transform: transform ? `translate3d(${transform.x}px, ${transform.y}px, 0)` : undefined,
        opacity: isDragging ? 0.4 : 1,
        cursor: podeArrastar ? 'grab' : 'default',
        touchAction: 'none',
        zIndex: isDragging ? 10 : undefined,
        position: 'relative',
      }}
      {...(podeArrastar ? { ...attributes, ...listeners } : {})}
    >
      {children}
    </div>
  )
}

function Coluna<T>({ coluna, idDe, renderCartao, podeArrastar, vazio }: { coluna: ColunaKanban<T> } & Omit<Props<T>, 'colunas' | 'onMover'>) {
  const { token } = theme.useToken()
  const { setNodeRef, isOver } = useDroppable({ id: `coluna-${coluna.id}`, data: { coluna: coluna.id } })
  return (
    <div
      ref={setNodeRef}
      style={{
        minWidth: 280,
        flex: '1 0 280px',
        background: isOver ? token.colorPrimaryBg : token.colorFillQuaternary,
        borderRadius: 10,
        padding: 10,
        transition: 'background 0.15s',
      }}
    >
      <Flex align="center" gap={8} style={{ marginBottom: 10 }}>
        <Badge color={coluna.cor} />
        <Text strong>{coluna.titulo}</Text>
        <Badge count={coluna.itens.length} showZero color="#8a948b" />
      </Flex>
      <Flex vertical gap={8} style={{ minHeight: 120, maxHeight: 'calc(100vh - 300px)', overflowY: 'auto' }}>
        {coluna.itens.length === 0 && <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description={vazio ?? 'Nenhum item'} />}
        {coluna.itens.map((item) => (
          <Cartao key={idDe(item)} item={item} id={idDe(item)} de={coluna.id} podeArrastar={podeArrastar}>
            {renderCartao(item, coluna)}
          </Cartao>
        ))}
      </Flex>
    </div>
  )
}

export default function KanbanColunas<T>({ colunas, idDe, renderCartao, onMover, podeArrastar, vazio }: Props<T>) {
  const sensors = useSensors(useSensor(PointerSensor, { activationConstraint: { distance: 8 } }))

  function handleDragEnd({ active, over }: DragEndEvent) {
    const para = over?.data.current?.coluna as string | undefined
    const de = active.data.current?.de as string | undefined
    const item = active.data.current?.item as T | undefined
    if (!para || !de || item === undefined || para === de) return
    onMover(item, de, para)
  }

  return (
    <DndContext sensors={sensors} onDragEnd={handleDragEnd}>
      <Flex gap={12} align="start" style={{ overflowX: 'auto', paddingBottom: 8 }}>
        {colunas.map((c) => (
          <Coluna key={c.id} coluna={c} idDe={idDe} renderCartao={renderCartao} podeArrastar={podeArrastar} vazio={vazio} />
        ))}
      </Flex>
    </DndContext>
  )
}
