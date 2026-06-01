# Settlement Reconciliation Service

## Contexto

Você está entrando no time de engenharia de uma fintech que processa liquidações de pagamentos para merchants. O
desenvolvedor anterior saiu da empresa e deixou documentação sobre o serviço que estava construindo, mas não concluiu a
implementação.

Sua missão: **construir o Settlement Reconciliation Service** — um serviço que compara transações liquidadas por um
processador de pagamentos externo com os registros internos do nosso sistema, identificando discrepâncias.

O desenvolvedor anterior deixou notas, especificações e exemplos na pasta `docs/` deste repositório. **Explore esses
arquivos antes de começar a implementar.**

## Requisitos

### Obrigatórios

- **Linguagem e framework:** Kotlin + Spring Boot
- **Banco de dados:** PostgreSQL (docker-compose fornecido)
- **Testes automatizados:** Testes unitários são obrigatórios. Testes de integração são bem-vindos.
- **Seed data:** As transações internas de exemplo (`docs/sample-files/internal-transactions.json`) devem ser carregadas
  no banco de forma automatizada (migration, seed script, ou outro mecanismo à sua escolha).

### Funcionalidades

1. **Upload de arquivo de liquidação:** Endpoint que recebe um arquivo CSV do processador de pagamentos junto com a
   `referenceDate` correspondente, e dispara o processo de reconciliação (veja `docs/processor-api-spec.md`).

2. **Reconciliação:** Comparação entre as transações do arquivo recebido e as transações internas do sistema,
   categorizando cada transação conforme as regras do domínio.

3. **Consulta de resultados:** Endpoint para consultar os resultados de uma reconciliação, com suporte a filtros (ex:por
   categoria, por merchant).

4. **Estatísticas:** Endpoint que retorna um resumo estatístico de uma execução de reconciliação (totais por categoria,
   percentuais, etc).

### Documentação complementar

As regras de negócio, especificações técnicas e exemplos de dados estão na pasta `docs/`. Recomendamos fortemente que
você leia esses arquivos antes de começar:

- `docs/processor-api-spec.md` — Especificação do arquivo do processador
- `docs/domain-glossary.md` — Glossário e regras do domínio
- `docs/sample-files/` — Exemplos de dados
- `docs/architecture-notes.md` — Notas do desenvolvedor anterior

## Como começar

1. **Faça um fork** deste repositório para sua conta pessoal do GitHub.
2. Clone o seu fork e trabalhe nele normalmente.
3. Suba o banco de dados:

```bash
docker-compose up -d

# O PostgreSQL estará disponível em localhost:5432
# Database: settlement_db
# User: app
# Password: app
```

## Entrega

1. Ao finalizar, **abra um Pull Request do seu fork para o repositório original** (branch `main`).
2. Preencha as seções abaixo no README do seu PR com informações sobre sua implementação. Além do código, essa
   documentação é parte importante da avaliação.

---

## Como rodar

### Pré-requisitos

- Docker e Docker Compose
- Java 21+ (o projeto usa Java 25 no toolchain, mas JDK 21+ é suficiente)
- AWS CLI (opcional — apenas para criar o bucket S3 manualmente antes do startup)

### Opção 1 — Script automatizado (recomendado)

O script `start.sh` sobe toda a infraestrutura, aguarda cada serviço ficar saudável, compila e inicia a aplicação:

```bash
./start.sh
```

O que ele faz em sequência:

1. `docker compose up -d` — PostgreSQL, Zookeeper, Kafka, LocalStack (S3)
2. Aguarda PostgreSQL, Kafka e LocalStack ficarem healthy
3. Cria o bucket S3 `settlement-reconciliation` (se AWS CLI disponível)
4. Cria o tópico Kafka `settlement.reconciliation.events`
5. `./gradlew bootJar` — compila e empacota
6. Inicia a aplicação na porta 8080 em background

Quando finalizar, acesse:

| Recurso             | URL                                         |
|---------------------|---------------------------------------------|
| Swagger UI          | http://localhost:8080/swagger-ui.html       |
| API base            | http://localhost:8080/api/v1/reconciliation |
| Health check        | http://localhost:8080/actuator/health       |
| OpenAPI spec (JSON) | http://localhost:8080/api-docs              |

```bash
# Ver logs em tempo real
tail -f build/app.log

# Parar só a aplicação
kill $(cat build/app.pid)

# Parar tudo
kill $(cat build/app.pid) && docker compose down
```

### Opção 2 — Manual

```bash
# 1. Sobe infraestrutura
docker compose up -d

# 2. Compila e roda
./gradlew bootRun
```

### Rodando os testes

```bash
./gradlew test
```

Os testes são unitários (JUnit 5 + MockK) e não dependem de infraestrutura externa — usam H2 in-memory com Liquibase
desativado.

---

## Premissas e decisões

### Arquitetura

Optei por **Clean Architecture com padrão Hexagonal**. O domínio não conhece Spring, JPA nem Kafka — só Kotlin puro. As
dependências apontam para dentro: infraestrutura depende da aplicação, que depende do domínio.

```
domain/       → entidades, exceções, interfaces de repositório
application/  → casos de uso, ports (interfaces de saída)
infrastructure/ → JPA, Kafka, S3, CSV parser
presentation/ → controllers REST, DTOs, exception handler
```

### `referenceDate` — interpretação

O campo `referenceDate` é o **dia de liquidação ao qual o CSV se refere**, não a data de upload. Ele é informado
explicitamente pelo cliente (form field `referenceDate`). A validação rejeita datas futuras e datas com mais de 90
dias — conforme especificado em `domain-glossary.md`.

### Janela de 7 dias

O filtro `[referenceDate - 7 dias, referenceDate]` é aplicado **apenas no lado interno** (campo `createdAt` das
transações internas). Todas as linhas do CSV são processadas independentemente de quando foram liquidadas. A janela usa
o último nanosegundo do dia (`plusDays(1).atStartOfDay().minusNanos(1)`) para não perder transações com timestamp de
milissegundo próximo à meia-noite.

### Deduplicação de CSV

O processador pode enviar linhas repetidas com o mesmo `transaction_id` (bug conhecido). O tratamento é via
`associateBy { it.transactionId }` — a última ocorrência prevalece, e a entrada é processada uma única vez.

### Transações REVERSED

A especificação (`processor-api-spec.md`) é explícita: transações `REVERSED` **não devem ser ignoradas** — participam do
processo de reconciliação normalmente. Nenhuma filtragem por status é aplicada no CSV.

### Uma reconciliação por `referenceDate`

A unicidade é garantida em duas camadas: constraint `UNIQUE (reference_date)` no banco e verificação explícita no use
case antes de processar o arquivo. Isso evita race conditions e duplicidade nos resultados.

### S3 e Kafka — resiliência

- **S3**: falhas de upload são capturadas com try-catch e logadas. A reconciliação prossegue normalmente — o`storageKey`
  fica `null` no run.
- **Kafka**: o envio é fire-and-forget (`whenComplete` assíncrono). Falhas são logadas mas nunca propagam para o fluxo
  principal. A reconciliação não depende do Kafka estar disponível.

### Seed data

Carregado via migration Liquibase (`V004__seed_internal_transactions.sql`) com os 20 registros exatos de
`docs/sample-files/internal-transactions.json`, com UUIDs fixos e determinísticos para idempotência.

---

## Visão geral da arquitetura

```
┌─────────────────────────────────────────────────────────────────┐
│  Presentation Layer                                             │
│  ReconciliationController (REST)  ←→  GlobalExceptionHandler   │
└────────────────────┬────────────────────────────────────────────┘
                     │ chama
┌────────────────────▼────────────────────────────────────────────┐
│  Application Layer                                              │
│  ReconcileSettlementsUseCase                                    │
│  GetReconciliationRunUseCase                                    │
│  Ports: CsvStoragePort, ReconciliationEventPort                 │
└──────┬────────────────────┬──────────────────┬──────────────────┘
       │ domain             │ implements       │ implements
┌──────▼──────┐   ┌─────────▼──────┐  ┌───────▼──────────────────┐
│  Domain     │   │  Infrastructure │  │  Infrastructure          │
│  Entities   │   │  JPA Repos      │  │  KafkaEventProducer      │
│  Exceptions │   │  SettlementCSV  │  │  S3CsvStorageAdapter     │
│  Repo ifaces│   │  Parser         │  │                          │
└─────────────┘   └─────────────────┘  └──────────────────────────┘
                          │
          ┌───────────────┼────────────────┐
          ▼               ▼                ▼
      PostgreSQL        Kafka           LocalStack
      (Liquibase)   (settlement.       (S3 bucket)
                  reconciliation.
                     events)
```

### Fluxo de uma reconciliação

```
POST /run (CSV + referenceDate)
  1. Valida referenceDate (não futura, não > 90 dias, única)
  2. Armazena CSV no S3 → retorna storageKey
  3. Deduplica linhas do CSV por transaction_id
  4. Busca transações internas: createdAt IN [referenceDate-7d, referenceDate]
  5. Classifica cada transação:
     - transaction_id em ambos + |diff| ≤ 0.01  → MATCHED
     - transaction_id em ambos + |diff| > 0.01  → MISMATCHED
     - só no CSV                                → UNRECONCILED_PROCESSOR
     - só interno (dentro da janela)            → UNRECONCILED_INTERNAL
  6. Persiste ReconciliationRun + entries no PostgreSQL
  7. Publica ReconciliationCompletedEvent no Kafka
     (alertRequired = true se discrepancy rate > 5%)
```

### Migrations Liquibase

| Migration | Descrição                                               |
|-----------|---------------------------------------------------------|
| V001      | Cria tabela `internal_transaction`                      |
| V002      | Cria tabela `reconciliation_run`                        |
| V003      | Cria tabela `reconciliation_entry`                      |
| V004      | Seed — 20 transações de `internal-transactions.json`    |
| V005      | Adiciona coluna `merchant_id` em `reconciliation_entry` |
| V006      | Adiciona coluna `storage_key` em `reconciliation_run`   |

---

## Documentação da API

A documentação interativa completa está disponível via Swagger UI em **http://localhost:8080/swagger-ui.html** após
subir a aplicação.

### Endpoints

#### `POST /api/v1/reconciliation/run`

Recebe o CSV do PaySettler e executa a reconciliação.

**Request** — `multipart/form-data`

| Campo           | Tipo                | Obrigatório | Descrição                                             |
|-----------------|---------------------|-------------|-------------------------------------------------------|
| `referenceDate` | string (YYYY-MM-DD) | ✅           | Dia de liquidação ao qual o CSV se refere             |
| `file`          | file (text/csv)     | ✅           | Arquivo CSV do processador (UTF-8, separador vírgula) |

**Respostas**

| Status            | Descrição                                                     |
|-------------------|---------------------------------------------------------------|
| `200 OK`          | Reconciliação executada — retorna `ReconciliationRunResponse` |
| `400 Bad Request` | `referenceDate` ausente, mal formatada, futura ou > 90 dias   |
| `409 Conflict`    | Já existe uma reconciliação para esta `referenceDate`         |

```json
// 200 OK
{
  "id": "550e8400-e29b-41d4-a716-446655440000",
  "referenceDate": "2025-03-15",
  "fileName": "settlement-2025-03-15.csv",
  "storageKey": "reconciliations/2025-03-15/settlement-2025-03-15.csv",
  "status": "COMPLETED",
  "startedAt": "2025-03-16T09:00:00Z",
  "finishedAt": "2025-03-16T09:00:01Z",
  "statistics": {
    "total": 15,
    "matched": 12,
    "mismatched": 1,
    "unreconciledProcessor": 1,
    "unreconciledInternal": 1
  },
  "entries": [
    {
      "transactionId": "a1b2c3d4-e5f6-7890-abcd-ef1234567890",
      "merchantId": "MERCH_001",
      "category": "MATCHED",
      "processorAmount": "250.00",
      "internalAmount": "250.00",
      "difference": null,
      "processorStatus": "SETTLED"
    }
  ]
}
```

```json
// 400 Bad Request
{
  "message": "referenceDate cannot be in the future: 2099-01-01"
}

// 409 Conflict
{
  "message": "A reconciliation run for referenceDate 2025-03-15 already exists"
}
```

---

#### `GET /api/v1/reconciliation/results/{id}`

Retorna o resultado de um run com filtros opcionais.

**Path** — `id`: UUID do run

**Query params** (todos opcionais)

| Parâmetro    | Tipo   | Exemplo      | Descrição                                                                                         |
|--------------|--------|--------------|---------------------------------------------------------------------------------------------------|
| `category`   | string | `MISMATCHED` | Filtra por categoria (`MATCHED`, `MISMATCHED`, `UNRECONCILED_PROCESSOR`, `UNRECONCILED_INTERNAL`) |
| `merchantId` | string | `MERCH_001`  | Filtra por merchant                                                                               |

**Respostas**

| Status            | Descrição                                                            |
|-------------------|----------------------------------------------------------------------|
| `200 OK`          | Retorna `ReconciliationRunResponse` (entradas podem estar filtradas) |
| `400 Bad Request` | Valor inválido para `category`                                       |
| `404 Not Found`   | Run não encontrado                                                   |

---

#### `GET /api/v1/reconciliation/results/{id}/statistics`

Retorna estatísticas completas de um run (sempre sobre o universo completo, sem filtros).

**Respostas**

| Status          | Descrição                                  |
|-----------------|--------------------------------------------|
| `200 OK`        | Retorna `ReconciliationStatisticsResponse` |
| `404 Not Found` | Run não encontrado                         |

```json
// 200 OK
{
  "runId": "550e8400-e29b-41d4-a716-446655440000",
  "referenceDate": "2025-03-15",
  "totalTransactions": 15,
  "matchedCount": 12,
  "matchedPercentage": 80.0,
  "mismatchedCount": 1,
  "mismatchedPercentage": 6.67,
  "unreconciledProcessorCount": 1,
  "unreconciledProcessorPercentage": 6.67,
  "unreconciledInternalCount": 1,
  "unreconciledInternalPercentage": 6.67,
  "totalDiscrepancyAmount": "50.01",
  "discrepancyRate": 0.2,
  "alertRequired": true
}
```

### Categorias de reconciliação

| Categoria                | Condição                                                 |
|--------------------------|----------------------------------------------------------|
| `MATCHED`                | Existe em ambos os lados, diferença de valor ≤ R$ 0,01   |
| `MISMATCHED`             | Existe em ambos os lados, diferença de valor > R$ 0,01   |
| `UNRECONCILED_PROCESSOR` | Presente no CSV, sem correspondência interna             |
| `UNRECONCILED_INTERNAL`  | Presente internamente (janela de 7 dias), ausente no CSV |

---

## O que faria diferente em produção

### Performance para arquivos grandes (até 500 mil linhas)

A implementação atual carrega o CSV inteiro em memória (`csvContent: String`) e todos os registros internos da janela de
7 dias em uma única query. Para os volumes citados em `architecture-notes.md` (até 500k linhas em Black Friday), isso
pode esgotar a heap.

O que mudaria:

- **CSV**: processar em streaming linha a linha com `BufferedReader`, construindo o mapa de forma incremental sem
  materializar a lista completa
- **Transações internas**: paginar a query com `Pageable` ou usar cursor-based iteration para não trazer 500k registros
  de uma vez
- **Reconciliação**: processar em batches e salvar resultados incrementalmente em vez de acumular em memória

### Processamento assíncrono

Para arquivos grandes, o upload deveria retornar imediatamente um `runId` com status `IN_PROGRESS`, e a reconciliação
rodaria em background (via Kafka consumer ou job scheduler). O cliente então pesquisaria o status pelo ID.

### Kafka — retry e dead-letter queue

A publicação atual é fire-and-forget. Em produção: configurar retries com backoff exponencial, definir um DLQ (
`settlement.reconciliation.events.dlq`) para mensagens que falham após todas as tentativas, e monitorar o lag do
consumer via Grafana.

### Observabilidade

- Métricas com Micrometer + Prometheus: duração de cada reconciliação, taxa de discrepância por run, throughput de
  linhas/segundo
- Tracing distribuído com OpenTelemetry para correlacionar o upload com o processamento e a publicação Kafka
- Alertas automáticos quando `alertRequired = true` chegar ao consumer de alertas

### Autenticação e autorização

Os endpoints estão sem segurança. Em produção: Spring Security com JWT ou OAuth2 (client_credentials para a integração
com PaySettler, user token para o time de operações consultar resultados).

### Testes de integração com Testcontainers

Os testes atuais usam H2 + MockK. Para validar comportamentos reais (queries com `BETWEEN`, Liquibase migrations,
comportamento de UNIQUE constraints), adicionaria testes de integração com Testcontainers (PostgreSQL real + Kafka
real), separados dos testes unitários em um source set `integrationTest`.

### Idempotência no reprocessamento

Hoje, se uma reconciliação falhar parcialmente, não é possível reexecutá-la porque o `referenceDate` já existe.
Adicionaria um status `FAILED` que permitisse reprocessar o mesmo dia, ou um endpoint de retry explícito.

---

## Tempo gasto

Este projeto foi desenvolvido ao longo de **3 dias (~14 horas no total)**, com foco em cobertura completa dos
requisitos, qualidade do código e documentação.

---

### Dia 1 — Leitura, arquitetura e domínio (~4h)

- **Análise dos docs** (1h): leitura de `domain-glossary.md`, `processor-api-spec.md`, `architecture-notes.md` e dos
  arquivos de exemplo — necessário para entender as regras de negócio antes de escrever qualquer linha de código
- **Decisão de arquitetura** (30min): Clean Architecture com Hexagonal — domínio sem dependências de framework, ports
  para Kafka e S3, repositórios como interfaces no domínio
- **Camada de domínio** (1h): entidades `Transaction`, `ReconciliationRun`, `ReconciliationEntry`, enums
  `ReconciliationCategory` e `RunStatus`, exceções específicas (`InvalidReferenceDateException`,
  `DuplicateReconciliationRunException`), interfaces de repositório
- **Casos de uso** (1h): `ReconcileSettlementsUseCase` com as regras completas — validação de `referenceDate`, janela de
  7 dias, deduplicação de CSV, algoritmo de categorização, evento Kafka; `GetReconciliationRunUseCase` com filtros por
  `category` e `merchantId`
- **Parser CSV** (30min): implementação própria sem dependência externa, com suporte a aspas RFC-4180

> **Resultado**: lógica de negócio completa e testável, sem dependências de infraestrutura.

---

### Dia 2 — Infraestrutura, testes e integração (~6h)

- **Camada JPA** (1h): entidades `TransactionJpaEntity`, `ReconciliationRunJpaEntity`, `ReconciliationEntryJpaEntity`
  com relacionamento `@OneToMany` lazy, mappers de/para domínio, repositórios Spring Data (`findByCreatedAtBetween`,
  `existsByReferenceDate`)
- **Migrations Liquibase** (1h): 6 changesets — criação das 3 tabelas, seed com os 20 registros de
  `internal-transactions.json` (UUIDs determinísticos para idempotência), adição de `merchant_id` e `storage_key`
- **Kafka** (1h): `KafkaReconciliationEventProducer` publicando `ReconciliationCompletedEvent` em
  `settlement.reconciliation.events`; `KafkaConfig` com `ProducerFactory<String, Any>` explícito (necessário para
  contornar conflito de tipos genéricos com a auto-configuração do Spring Boot 4)
- **S3** (45min): `S3CsvStorageAdapter` armazenando CSV em `reconciliations/{referenceDate}/{fileName}`; `S3Config` com
  endpoint override para LocalStack; bucket criado no `@PostConstruct` com fallback silencioso
- **Testes unitários** (1h30): 47 testes com JUnit 5 + MockK cobrindo todos os cenários — categorias de reconciliação,
  deduplicação, validações de `referenceDate`, alerta Kafka, storage S3, filtros de consulta, estatísticas
- **Controller + exceções** (45min): `ReconciliationController` com os 3 endpoints, `GlobalExceptionHandler` mapeando
  exceções de domínio para HTTP 400/409, `MockMvcBuilders.standaloneSetup` nos testes de integração

> **Resultado**: 47 testes passando, todos os endpoints funcionando, infraestrutura completa.

---

### Dia 3 — Refinamento, DevEx e documentação (~4h)

- **Swagger / OpenAPI** (1h): `springdoc-openapi-starter-webmvc-ui` com `@Operation`, `@ApiResponses`, `@Parameter` e
  `@Schema` em todos os endpoints e DTOs; `OpenApiConfig` com descrição das regras de negócio
- **`start.sh`** (1h): script que sobe toda a infra Docker com healthchecks, aguarda cada serviço ficar saudável, cria
  bucket S3 e tópico Kafka, compila e inicia a aplicação em background com logs e PID
- **Correções de bugs** (1h): `LazyInitializationException` nos endpoints de consulta (corrigido com
  `@Transactional(readOnly = true)` nos repositórios); precisão da janela temporal (`23:59:59` →
  `plusDays(1).minusNanos(1)` para capturar milissegundos finais do dia)
- **README e revisão final** (1h): preenchimento de todas as seções obrigatórias do README com premissas, arquitetura,
  documentação da API e considerações de produção

> **Resultado**: projeto completo, documentado e pronto para avaliação.

---

### Resumo

| Dia       | Foco principal                                                 | Horas    |
|-----------|----------------------------------------------------------------|----------|
| 1         | Leitura dos docs, arquitetura, domínio e casos de uso          | ~4h      |
| 2         | JPA, migrations, Kafka, S3, testes (47 unitários + integração) | ~6h      |
| 3         | Swagger, `start.sh`, correção de bugs, README                  | ~4h      |
| **Total** |                                                                | **~14h** |

---

## Ferramentas de IA utilizadas

### Claude Code (Anthropic)

Principal ferramenta de IA utilizada ao longo de todo o projeto, operada via CLI diretamente no terminal. O uso foi
intencional e direcionado — cada prompt tinha um escopo definido, e o output era revisado antes de ser incorporado.

#### Como foi utilizado

**Domínio e casos de uso**
Prompts descrevendo as regras do `domain-glossary.md` e da `processor-api-spec.md` para geração da camada de domínio:
entidades, enums, exceções específicas e interfaces de repositório. O algoritmo de reconciliação (categorização, janela
de 7 dias, tolerância de R$ 0,01) foi especificado via prompt com as regras exatas do glossário.

**Testes unitários**
Geração dos 47 testes com JUnit 5 + MockK, cobrindo os cenários definidos nos requisitos: cada categoria de
reconciliação, deduplicação de CSV, validações de `referenceDate`, alerta Kafka por discrepância > 5%, comportamento do
S3 com falha, filtros de consulta e estatísticas. Os testes foram usados como validação contínua da lógica implementada.

**Infraestrutura Docker e `start.sh`**
Auxílio na montagem do `docker-compose.yml` com Zookeeper, Kafka e LocalStack, incluindo a definição de `healthcheck`
por serviço. O script `start.sh` foi gerado com suporte a detecção automática de `docker compose` vs `docker-compose`,
verificação de containers via `docker inspect` e criação automatizada de bucket e tópico.

**Documentação e Swagger**
Geração das anotações `@Operation`, `@ApiResponses`, `@Parameter` e `@Schema` no controller e DTOs, com descriptions e
exemplos baseados nos arquivos de spec do projeto. O `OpenApiConfig` com a descrição completa das regras de negócio
também foi produzido com auxílio da ferramenta.

**Validação dos requisitos**
Ao final da implementação, um prompt de revisão cruzou cada item do README e dos docs (`domain-glossary.md`,
`processor-api-spec.md`, `architecture-notes.md`) contra o que foi implementado — identificando a imprecisão no
`windowEnd` (`23:59:59` vs `plusDays(1).minusNanos(1)`) e as seções do README que precisavam ser preenchidas.

#### Postura de uso

A IA foi usada como par de programação, não como substituto de raciocínio. Cada output foi lido, entendido e ajustado
quando necessário — decisões arquiteturais (Clean Architecture, escolha de `@Transactional` vs `JOIN FETCH`,
fire-and-forget no Kafka) foram tomadas com julgamento próprio.
