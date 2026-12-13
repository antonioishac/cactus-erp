#!/usr/bin/env python3
"""Gera src/shared/api/generated/contrato.<servico>.ts: checagem em compilação dos tipos *Request/*Response
escritos à mão (features/**/types.ts) contra o OpenAPI do backend (<servico>.d.ts, de `npm run gen:api`).

Uso: python scripts/gerar-contratos.py <servico> <pasta-feature> [<pasta-feature> ...]
Só entram tipos cujo nome existe nos schemas do serviço; os demais são ignorados (e listados).
  - Request : manual atribuível ao do backend (o que o front envia é aceito).
  - Response: todo campo lido existe na resposta (só presença do nome; springdoc não marca obrigatórios).
"""
import re
import sys
from pathlib import Path

raiz = Path(__file__).resolve().parent.parent
servico, features = sys.argv[1], sys.argv[2:]
dts = (raiz / f"src/shared/api/generated/{servico}.d.ts").read_text(encoding="utf-8")
schemas = set(re.findall(r"^        (\w+): \{", dts, re.M))

linhas, ignorados = [], []
for f in features:
    arq = raiz / f"src/features/{f}/types.ts"
    nomes = sorted(set(re.findall(r"^export interface (\w+(?:Request|Response))\b", arq.read_text(encoding="utf-8"), re.M)))
    for n in nomes:
        if n not in schemas:
            ignorados.append(f"{f}/{n}")
            continue
        alias = f"{f.replace('-', '_')}"
        if n.endswith("Request"):
            linhas.append(f"export const {alias}_{n}: Aceito<{alias}.{n}, S['{n}']> = true")
        else:
            linhas.append(f"export const {alias}_{n}: CamposExistem<{alias}.{n}, S['{n}']> = true")

imports = "\n".join(f"import type * as {f.replace('-', '_')} from '@features/{f}/types'" for f in features)
cab = f"""// GERADO por scripts/gerar-contratos.py ({servico}) — não editar à mão.
// Verificação de contrato em compilação: tipos escritos à mão x OpenAPI do backend ({servico}.d.ts).
//  - Request: o que o frontend envia precisa ser aceito pelo backend.
//  - Response: todo campo que o frontend lê precisa existir na resposta (só presença do nome).
{imports}
import type {{ components }} from './{servico}'

type S = components['schemas']
type Aceito<Enviado, Esperado> = [Enviado] extends [Esperado] ? true : never
type CamposExistem<Manual, Gerado> = [keyof Manual] extends [keyof Gerado] ? true : never

"""
(raiz / f"src/shared/api/generated/contrato.{servico}.ts").write_text(cab + "\n".join(linhas) + "\n", encoding="utf-8")
print(f"{servico}: {len(linhas)} contratos; ignorados (sem schema homônimo): {len(ignorados)}")
