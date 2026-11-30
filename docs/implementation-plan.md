# Plano de Implementação — Settlement Reconciliation Service

> Documento vivo. Marque as etapas conforme forem concluídas e registre aqui qualquer mudança de rumo.
> As decisões marcadas com **[DECISÃO]** devem ir para a seção "Premissas e decisões" do README final.

## 1. Visão geral da solução

```
                POST /api/v1/reconciliations (multipart: file + referenceDate)
                                   │
                                   ▼
   ┌──────────────┐   valida   ┌──────────────────┐  salva arquivo temp + cria run (RUNNING)
   │  Controller  │──────────▶ │ ReconciliationSvc│──────────────────────────────┐
   └──────────────┘            └──────────────────┘                              │
         ▲  202 + runId                 │ @Async (executor dedicado)             │
         │                              ▼                                        ▼
         │                 ┌──────────────────────────┐                ┌──────────────────┐
         │                 │ CsvSettlementReader       │ stream, chunks │ reconciliation_  │
         │                 │ (Commons CSV, streaming)  │──────────────▶ │ run              │
         │                 └──────────────────────────┘                └──────────────────┘
         │                              │ chunk de N linhas (ex.: 5.000)
         │                              ▼
         │                 ┌──────────────────────────┐  busca internas  ┌──────────────────┐
         │                 │ TransactionClassifier     │◀───────────────│ internal_        │
         │                 │ (domínio puro, BigDecimal)│  por id (ANY)   │ transaction      │
         │                 └──────────────────────────┘                 └──────────────────┘
         │                              │ batch insert (ON CONFLICT → duplicate_count++)
         │                              ▼
         │                 ┌──────────────────────────┐
         │                 │ reconciliation_result     │◀── ao final: INSERT … SELECT das
         │                 └──────────────────────────┘     internas da janela sem resultado
         │                              │                    (UNRECONCILED_INTERNAL)
         │                              ▼
         │                 estatísticas → run COMPLETED → evento ReconciliationCompleted
         │                                                   └─▶ alerta se discrepância > 5%
   GET /runs/{id}, /results, /statistics
```

**Por que assim:** arquivos de até 500k linhas não podem ser carregados inteiros em memória nem processados
dentro da thread HTTP. O CSV é lido em streaming e em chunks, a regra de classificação é uma função pura
(fácil de testar unitariamente) e o "lado interno" que sobrou é resolvido com uma única query no banco.

## 2. Modelo de dados (Liquibase)

| Tabela | Colunas principais | Índices |
|---|---|---|
| `internal_transaction` | `transaction_id` (PK), `merchant_id`, `amount numeric(19,2)`, `currency char(3)`, `created_at timestamptz`, `status`, `description` | `created_at` |
| `reconciliation_run` | `id uuid` (PK), `file_name`, `file_sha256`, `reference_date date`, `window_start`, `window_end`, `status` (RUNNING/COMPLETED/FAILED), `started_at`, `finished_at`, `created_at`, `total_rows`, `invalid_rows`, `duplicate_rows`, `error_message` | `created_at` |
| `reconciliation_result` | `id bigserial`, `run_id` (FK), `transaction_id`, `merchant_id`, `category`, `reason`, `processor_amount`, `internal_amount`, `amount_difference`, `currency`, `processor_status`, `internal_status`, `settled_at`, `internal_created_at`, `processor_reference`, `duplicate_count` | `UNIQUE(run_id, transaction_id)`, `(run_id, category)`, `(run_id, merchant_id)` |
| `reconciliation_row_error` | `run_id`, `line_number`, `raw_line`, `message` | `run_id` |

Changesets (SQL formatado do Liquibase):
1. `001-create-internal-transaction.sql`
2. `002-create-reconciliation-tables.sql`

Seed: em vez de um changeset, um `ApplicationRunner` idempotente lê o próprio `docs/sample-files/internal-transactions.json`
(copiado para o classpath pelo `processResources`), evitando manter uma segunda cópia dos dados. Desligável com
`reconciliation.seed.enabled=false`.

## 3. Regras de domínio (resumo implementável)

| Situação | Categoria | `reason` |
|---|---|---|
| Existe nos dois lados, `abs(diff) <= 0.01`, mesmos merchant/moeda/status compatível | `MATCHED` | — |
| Existe nos dois lados, `abs(diff) > 0.01` | `MISMATCHED` | `AMOUNT_MISMATCH` |
| Existe nos dois lados, moeda diferente | `MISMATCHED` | `CURRENCY_MISMATCH` |
| Existe nos dois lados, merchant diferente | `MISMATCHED` | `MERCHANT_MISMATCH` |
| Processador `REVERSED` e interno `COMPLETED` | `MISMATCHED` | `STATUS_MISMATCH` **[DECISÃO]** |
| Só no CSV (qualquer data) | `UNRECONCILED_PROCESSOR` | — |
| Só no interno, `created_at` dentro de `[ref-7d, ref]` | `UNRECONCILED_INTERNAL` | — |
| Só no interno, fora da janela | ignorada | — |

Detalhes:
- Valores sempre em `BigDecimal` (nunca `Double`); tolerância **inclusiva** (`<= 0.01`).
- Janela: `windowStart = referenceDate.minusDays(7).atStartOfDay(UTC)`, `windowEnd = referenceDate.plusDays(1).atStartOfDay(UTC)` (exclusivo) — equivalente ao intervalo inclusivo de datas da spec. **[DECISÃO]**
- `referenceDate`: obrigatória, `YYYY-MM-DD`, não futura, não mais antiga que 90 dias — validada com um `Clock` injetado.
- **Duplicatas no CSV [DECISÃO]:** a primeira ocorrência vale; as repetidas incrementam `duplicate_count` e somam em `duplicate_rows` do run. Se a duplicata tiver valor ou status diferente da primeira, a flag `duplicate_conflict` fica `true` (o `reason` continua descrevendo a classificação).
- **Linhas inválidas [DECISÃO]:** header errado → run rejeitado (`400`). Linha inválida (amount não numérico, data inválida, coluna faltando) → registrada em `reconciliation_row_error` e o run continua.
- **Mesmo arquivo enviado duas vezes [DECISÃO]:** cada upload gera um run novo (são execuções distintas); guardamos `file_sha256` para rastrear. Rejeitar duplicados fica como melhoria.

### Resultado esperado com os arquivos de amostra (`referenceDate=2025-03-15`)

| Categoria | Qtde | Transações |
|---|---|---|
| MATCHED | 13 | inclui `e5f6` (75,00×75,01), `b8c9` (62,49×62,50), `e1f2` (550,01×550,00) — limite da tolerância |
| MISMATCHED | 2 | `b4c5` (999,99×1050,00, linha duplicada) e `a3b4` (REVERSED) |
| UNRECONCILED_PROCESSOR | 0 | — |
| UNRECONCILED_INTERNAL | 5 | `d6e7`, `e7f8`, `f8a9`, `a9b0`, `b0c1` |
| **Total** | **20** | discrepância 7/20 = 35% → **dispara alerta** |

Esse cenário vira o teste de integração principal.

### O problema da data das amostras **[DECISÃO]**

As amostras são de março/2025; com a regra de 90 dias, `referenceDate=2025-03-15` retornaria `400` hoje.
Solução: um bean `Clock` configurável. Por padrão usa `Clock.systemUTC()`; no profile `demo`
(`reconciliation.clock.fixed-date=2025-03-20`) o relógio é deslocado (`Clock.offset`) para começar em
2025-03-20 12:00 UTC e continua correndo, para que o avaliador consiga rodar o exemplo. A primeira versão usava
`Clock.fixed`, mas todos os runs saíam com o mesmo horário, o que quebrava a ordenação da listagem e zerava a duração.
Os dados do seed ficam fiéis aos arquivos originais.

## 4. API REST

Base: `/api/v1/reconciliations`. Erros no formato **Problem Details (RFC 9457)**.

| Método | Rota | Descrição | Respostas |
|---|---|---|---|
| `POST` | `/` (multipart: `file`, `referenceDate`) | Cria um run e processa de forma assíncrona | `202` + `Location` + `{runId, status}`; `400` (data inválida, arquivo vazio, header inválido); `413` arquivo grande demais; `415` content-type |
| `GET` | `/` | Lista os runs (paginado) | `200` |
| `GET` | `/{runId}` | Status e metadados do run | `200`, `404` |
| `GET` | `/{runId}/results?category=&merchantId=&page=&size=` | Resultados filtrados e paginados | `200`, `404`, `409` se o run ainda estiver `RUNNING` |
| `GET` | `/{runId}/statistics` | Totais, % e soma de valores por categoria, quebra por merchant, `alertTriggered` | `200`, `404`, `409` |

**[DECISÃO] Assíncrono:** com 500k linhas o processamento pode passar de dezenas de segundos; segurar a
request HTTP é frágil (timeouts de proxy). O arquivo é salvo em disco temporário, o run nasce `RUNNING`
e o cliente consulta `GET /{runId}`. Executor dedicado com pool pequeno e fila limitada para não derrubar o serviço.

## 5. Notificação de discrepâncias (bônus)

- Regra: `(mismatched + unreconciled_processor + unreconciled_internal) / total > 5%`. Denominador = total de
  transações distintas avaliadas (CSV deduplicado ∪ internas da janela). **[DECISÃO]**
- Porta de domínio `ReconciliationEventPublisher`. Implementação entregue: `LoggingReconciliationEventPublisher`
  (WARN quando o alerta dispara, DEBUG nos demais casos).
- Kafka **não foi implementado** (primeiro item do corte de escopo, §7). Como seria: outra implementação da mesma
  porta publicando o `ReconciliationCompletedEvent` (JSON) em `settlement.reconciliation.events`, chave = `runId`,
  sem mudar o restante do fluxo. Descrito no README em "O que faria diferente em produção".
- Produção: transactional outbox para garantir que o evento sai se e somente se o run foi salvo; schema Avro + Schema Registry.

## 6. Estratégia de testes

**Unitários (obrigatórios, sem Spring):**
- `TransactionClassifierTest` — todos os casos da tabela da seção 3; limites de 0,01 / 0,011 / -0,01; REVERSED; moeda e merchant diferentes.
- `ReferenceDateValidatorTest` — ausente, malformada, futura, hoje, exatamente 90 dias, 91 dias (com `Clock` fixo).
- `ReconciliationWindowTest` — bordas da janela (00:00 de ref-7, 23:59:59.999 de ref, 00:00 de ref+1).
- `CsvSettlementReaderTest` — campos com aspas e vírgula, BOM UTF-8, linhas em branco, header inválido, linha inválida.
- `ReconciliationStatisticsTest` (percentuais, limite exato de 5%, run vazio).
- Duplicatas são cobertas pelo teste de integração (a regra depende do `ON CONFLICT` no banco).

**Integração (Testcontainers + Postgres 16):**
- Seed carregado pelo `InternalTransactionSeeder` sobre o schema criado pelo Liquibase.
- Upload do CSV de amostra → aguarda `COMPLETED` → confere a tabela da seção 3.
- Filtros de `/results` e o payload de `/statistics`.
- Erros: `400` para cada validação de `referenceDate`, `404` run inexistente.

**Performance:** medido manualmente com um CSV gerado de 500k linhas contra a aplicação rodando com `-Xmx512m`
(resultado no README). Um teste automatizado com `@Tag("performance")` (já excluído do build padrão no Gradle) fica como melhoria.

## 7. Etapas

| # | Etapa | Status |
|---|---|---|
| 0 | Setup: foojay toolchain resolver, `rootProject.name`, Commons CSV, Testcontainers, `application.yml`, CLAUDE.md | ✅ |
| 1 | Banco: changesets Liquibase + seed automático | ✅ |
| 2 | Domínio: `TransactionClassifier`, janela, validador de data, estatísticas + testes unitários | ✅ |
| 3 | Leitura do CSV em streaming + testes | ✅ |
| 4 | Orquestração: chunks, batch insert, internas restantes, status do run, assíncrono | ✅ |
| 5 | API: controller, DTOs, paginação, Problem Details + teste de integração (Testcontainers) | ✅ |
| 6 | Notificação: porta + evento + publisher de log | ✅ (Kafka só documentado) |
| 7 | Performance: 500k linhas medido manualmente (12,4 s, `-Xmx512m`; comparação das 4 combinações no README); chunk 5.000 + `reWriteBatchedInserts` | ✅ (sem teste automatizado) |
| 8 | Documentação: README com todas as seções | ✅ |
| 8.1 | Refatoração: camadas MVC (interfaces + `impl/`), `domain/` por tipo, JPA → Spring JDBC, sem comentários | ✅ |
| 8.2 | Logs SLF4J por nível (INFO marcos, DEBUG fluxo/chunks, WARN atenção, ERROR falhas) | ✅ |
| 9 | Entrega: revisão final, PR do fork para `marvincomvc/software-test:main` ([marvincomvc/software-test#4](https://github.com/marvincomvc/software-test/pull/4)) | ✅ |

Corte de escopo se faltar tempo (nessa ordem): Kafka real → teste de performance automatizado → listagem de runs.
Nunca cortar: testes unitários, seed, as 4 funcionalidades, README.

## 8. Pontos para levar à conversa técnica

- Por que streaming + chunks em vez de carregar tudo ou fazer tudo em SQL (`COPY` + `FULL OUTER JOIN` seria a alternativa mais rápida para volumes ainda maiores).
- Tratamento de REVERSED e duplicatas.
- Assíncrono vs síncrono; o que muda com múltiplas instâncias (lock por run, fila).
- Outbox para o evento; idempotência do upload.
