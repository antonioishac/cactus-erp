// Verificação de contrato em tempo de compilação: os tipos escritos à mão em features/financeiro/types.ts
// precisam continuar atribuíveis ao que o backend publica no OpenAPI. Se o backend renomear/remover um campo
// obrigatório ou mudar um tipo, `tsc -b` falha aqui. Regenerar com `npm run gen:api financeiro`.
import type { BaixaRequest } from '@features/financeiro/types'
import type { components } from './financeiro'

type Schemas = components['schemas']

export type ContratoBaixaRequest = BaixaRequest extends Schemas['BaixaRequest'] ? true : never
export const contratoBaixaRequest: ContratoBaixaRequest = true
