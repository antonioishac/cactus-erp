# massa-demo

Gera massa de demonstração em todos os módulos pelas APIs REST reais (não por migrations).

1. `python stack.py subir` sobe os 14 serviços (precisa de MySQL e, para estoque, RabbitMQ).
2. Variável `PW` aponta para um arquivo com a senha de um usuário ADMIN local; `MASSA_USUARIO` é o login.
3. `passo1.py` a `passo6.py` em ordem (cadastros, equipe, suprimentos, comercial, financeiro, CRM/OS); `fiscal_prep.py` antes de gerar NF-e; `etl.py` roda o ETL do BI.
4. PDV: `token_stub.py` + `MASSA_PDV=1 mvn test -Dtest=MassaDemoPdvIT` na pasta `cactus-pdv` (schema `cactus_pdv_e2e`, nunca o real). `MassaDemoPdvIT#reenviaPendentes` reenvia rejeitados.
5. `python stack.py derrubar` ao terminar.

Nenhuma senha vai no repositório. Os scripts de compras não são idempotentes.
