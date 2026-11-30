# Settlement Reconciliation Service

## Contexto

Você está entrando no time de engenharia de uma fintech que processa liquidações de pagamentos para merchants. O desenvolvedor anterior saiu da empresa e deixou documentação sobre o serviço que estava construindo, mas não concluiu a implementação.

Sua missão: **construir o Settlement Reconciliation Service** — um serviço que compara transações liquidadas por um processador de pagamentos externo com os registros internos do nosso sistema, identificando discrepâncias.

O desenvolvedor anterior deixou notas, especificações e exemplos na pasta `docs/` deste repositório. **Explore esses arquivos antes de começar a implementar.**

## Requisitos

### Obrigatórios

- **Linguagem e framework:** Kotlin + Spring Boot
- **Banco de dados:** PostgreSQL (docker-compose fornecido)
- **Testes automatizados:** Testes unitários são obrigatórios. Testes de integração são bem-vindos.
- **Seed data:** As transações internas de exemplo (`docs/sample-files/internal-transactions.json`) devem ser carregadas no banco de forma automatizada (migration, seed script, ou outro mecanismo à sua escolha).

### Funcionalidades

1. **Upload de arquivo de liquidação:** Endpoint que recebe um arquivo CSV do processador de pagamentos junto com a `referenceDate` correspondente, e dispara o processo de reconciliação (veja `docs/processor-api-spec.md`).

2. **Reconciliação:** Comparação entre as transações do arquivo recebido e as transações internas do sistema, categorizando cada transação conforme as regras do domínio.

3. **Consulta de resultados:** Endpoint para consultar os resultados de uma reconciliação, com suporte a filtros (ex: por categoria, por merchant).

4. **Estatísticas:** Endpoint que retorna um resumo estatístico de uma execução de reconciliação (totais por categoria, percentuais, etc).

### Documentação complementar

As regras de negócio, especificações técnicas e exemplos de dados estão na pasta `docs/`. Recomendamos fortemente que você leia esses arquivos antes de começar:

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
2. Preencha as seções abaixo no README do seu PR com informações sobre sua implementação. Além do código, essa documentação é parte importante da avaliação.

### Como rodar

**Pré-requisitos:** Docker e um JDK 25. Se não houver JDK 25 instalado, o Gradle baixa um automaticamente
(plugin *foojay toolchain resolver*), basta ter qualquer JDK 17+ para iniciar o wrapper.

```bash
# 1. Banco
docker-compose up -d

# 2. Build + testes (os testes de integração usam Testcontainers e precisam do Docker rodando;
#    sem Docker eles são pulados automaticamente)
./gradlew build

# 3. Aplicação (porta 8080). O profile "demo" desloca o relógio para 2025-03-20 — veja "Premissas e decisões".
./gradlew bootRun --args='--spring.profiles.active=demo'
```

Ao subir, o Liquibase cria o schema e as transações de `docs/sample-files/internal-transactions.json` são
carregadas automaticamente. Para reconciliar o arquivo de exemplo:

```bash
curl -i -F "file=@docs/sample-files/settlement-example.csv" -F "referenceDate=2025-03-15" \
     http://localhost:8080/api/v1/reconciliations
# 202 Accepted + Location: /api/v1/reconciliations/{runId}

curl http://localhost:8080/api/v1/reconciliations/{runId}              # status do run
curl http://localhost:8080/api/v1/reconciliations/{runId}/statistics   # resumo
curl "http://localhost:8080/api/v1/reconciliations/{runId}/results?category=MISMATCHED&merchantId=MERCH_002"
```

Resultado esperado para as amostras: **13 matched, 2 mismatched, 0 unreconciled (processor), 5 unreconciled
(internal)** — 35% de discrepância, alerta disparado.

#### Testando pelo Postman

A pasta [`postman/`](postman/) tem uma collection com todas as chamadas, na ordem de uso, e asserções do
resultado esperado. O Bruno e o Insomnia importam o mesmo arquivo.

1. Suba o banco e a aplicação **com o profile `demo`** (passos 1 e 3 acima). Sem ele, a `referenceDate` das
   amostras volta `400` pela regra dos 90 dias.
2. Importe `postman/settlement-reconciliation.postman_collection.json`.
3. Em **Settings → General → Working directory**, escolha a raiz deste repositório. Os uploads já apontam
   para os CSVs com caminhos relativos a ela (`docs/sample-files/` e `postman/files/`), então não é preciso
   selecionar arquivo nenhum. Sem esse ajuste, o Postman se recusa a ler os arquivos (no Console aparece
   `PPERM: insecure file access outside working directory`), os uploads saem vazios e voltam `400`.
4. Rode a collection no **Runner**. As 26 requests ficam em três pastas, e a primeira grava o `runId` usado
   pelas outras:

| Pasta | O que confere |
|---|---|
| `1. Fluxo principal` | Upload (`202` + `Location`), status até `COMPLETED`, listagem, estatísticas (13/2/0/5, 35%, alerta), resultados com cada filtro, a tolerância de 0,01, o REVERSED, a duplicata e a paginação |
| `2. Linhas inválidas` | Um arquivo com 3 linhas ruins é aceito: `invalidRows = 3`, e as linhas válidas são reconciliadas |
| `3. Erros` | Cada `400` de `referenceDate`, arquivo e parâmetros, o `404` e o `415`, todos em Problem Details |

As variáveis ficam na própria collection: `baseUrl` (padrão `http://localhost:8080`) e `referenceDate`.
Ficam fora o `413` (arquivo acima de 200 MB) e o `409` (consultar um run ainda em andamento), que dependem de
um arquivo grande. Para o `409`, gere um CSV com algumas centenas de milhares de linhas, envie e consulte
`/results` logo em seguida.

### Premissas e decisões

| Tema | Ambiguidade | Decisão e motivo |
|---|---|---|
| **Data das amostras × regra de 90 dias** | As amostras são de março/2025; com a regra de 90 dias, `referenceDate=2025-03-15` seria rejeitada hoje. | Todo "agora" vem de um `Clock` injetado. O profile `demo` (`reconciliation.clock.fixed-date`) desloca o relógio para começar em 2025-03-20 12:00 UTC, e o tempo continua correndo a partir daí (assim os runs mantêm ordem e duração reais). Preferi isso a alterar as datas do seed, que ficaria diferente dos arquivos de referência. Efeito colateral visível: no profile `demo`, os timestamps dos runs também ficam em março de 2025. |
| **Status `REVERSED`** | A spec diz que REVERSED "participa normalmente", mas não diz em que categoria cai quando o interno está `COMPLETED`. | **MISMATCHED** com `reason = STATUS_MISMATCH`. Um estorno no processador com a venda ainda "concluída" do nosso lado é uma divergência contábil que operações precisa investigar, mesmo com valores iguais. Se o interno estiver em estado de estorno (`REVERSED`, `REFUNDED`, `CHARGEBACK`...) é MATCHED. |
| **Linhas duplicadas no CSV** | Bug conhecido do processador; nada diz como tratar. | A primeira ocorrência vale; as demais incrementam `duplicateCount` no resultado e `duplicateRows` no run. Se uma duplicata tiver valor ou status diferente da primeira, o resultado é marcado com `duplicateConflict = true`. A duplicata não conta como transação extra nas estatísticas. |
| **Tolerância** | "até R$ 0,01". | Inclusiva: `abs(diff) <= 0.01`. Sempre `BigDecimal` (com `Double`, 75,01 − 75,00 não é exatamente 0,01). |
| **Janela de 7 dias** | Intervalo de datas inclusivo vs. instantes. | `[referenceDate − 7 dias 00:00Z, referenceDate + 1 dia 00:00Z)` — inclui o dia de referência inteiro. Linhas do CSV fora da janela são processadas normalmente; o match por id com uma interna fora da janela também vale (o filtro só decide quem vira UNRECONCILED_INTERNAL). |
| **Outros motivos de mismatch** | A spec só fala de valor. | Também é MISMATCHED quando moeda ou merchant divergem. Ordem de prioridade do `reason`: moeda → valor → merchant → status. |
| **Linhas inválidas** | Nada definido. | Header sem as colunas obrigatórias → `400` na hora. Linha inválida (valor não numérico, data inválida, status desconhecido) → gravada em `reconciliation_row_error`, contada em `invalidRows`, e o restante do arquivo segue. Um arquivo diário não deve ser perdido por causa de uma linha. |
| **Processamento síncrono vs. assíncrono** | — | **Assíncrono**: o upload valida a request, salva o arquivo em disco temporário, cria o run `RUNNING` e devolve `202`. Arquivos de pico (500k linhas) não devem segurar uma request HTTP. O executor tem pool e fila limitados; acima disso responde `503`. |
| **Mesmo arquivo enviado duas vezes** | — | Cada upload é um run novo (são execuções distintas e auditáveis). O `fileSha256` é guardado para permitir detectar reenvio. |
| **Percentual do alerta** | "5% das transações" — de qual total? | `(mismatched + unreconciled processor + unreconciled internal) / transações distintas avaliadas`. Exatamente 5,00% não alerta; acima disso, sim. |
| **Seed** | Migration, script ou outro mecanismo. | O schema é 100% Liquibase. O seed é um `ApplicationRunner` idempotente (`ON CONFLICT DO NOTHING`) que lê o próprio `docs/sample-files/internal-transactions.json`, copiado para o classpath no build — sem duplicar dados. Pode ser desligado com `reconciliation.seed.enabled=false`. |
| **JPA × JDBC** | O dev anterior escolheu e configurou JPA/Hibernate (`architecture-notes.md` e `build.gradle.kts`), mas o README do desafio não o exige. | Troquei por **Spring JDBC** (`NamedParameterJdbcTemplate`) com SQL explícito, porque o caminho crítico é escrita em lote e agregação: `ON CONFLICT` para duplicatas, `INSERT … SELECT` para as internas sem match e `GROUP BY` para as estatísticas, que ficam diretos em SQL e indiretos via ORM. O controle do batch também permitiu ligar o `reWriteBatchedInserts`, que junto com o chunk de 5.000 levou 500 mil linhas de 105 s para 12 s, sem custo de dirty checking nem risco de N+1. |

### Visão geral da arquitetura

Camadas no estilo MVC, com interfaces separadas das implementações:

```
br.com.marvin.api
├── controller/            ReconciliationController (REST)
│   └── handler/           ApiExceptionHandler (Problem Details, RFC 9457)
├── service/               interfaces: ReconciliationService, ReconciliationProcessor, TransactionClassifier,
│   │                      ReferenceDateValidator, CsvSettlementReader, ReconciliationEventPublisher
│   └── impl/              implementações (@Service)
├── repository/            interfaces: InternalTransaction, ReconciliationRun, ReconciliationResult, RowError
│   └── impl/              implementações JDBC com SQL explícito (@Repository)
├── domain/
│   ├── enums/             ReconciliationCategory, MismatchReason, ProcessorStatus, RunStatus
│   ├── model/             SettlementRecord, InternalTransaction, ReconciliationRun, ReconciliationResult,
│   │                      ReconciliationWindow, ReconciliationStatistics, ...
│   ├── dto/response/      RunResponse, ResultResponse, StatisticsResponse, PageResponse
│   ├── event/             ReconciliationCompletedEvent
│   └── exception/         exceções de negócio mapeadas para 400/404/409/503
├── config/                ReconciliationProperties, Clock, executor
├── seed/                  InternalTransactionSeeder
└── utils/                 extensões genéricas: JDBC (Instant ↔ timestamptz), upload com SHA-256, tempo
```

Fluxo de um run:

```
POST (multipart) ──▶ valida referenceDate e header ──▶ arquivo temp + run RUNNING ──▶ 202
                                                          │ executor dedicado
                                                          ▼
  CSV em streaming ─▶ chunks de 5.000 linhas ─▶ dedup no chunk ─▶ busca internas por id (IN)
                    ─▶ classifica (domínio puro) ─▶ INSERT em lote (ON CONFLICT soma duplicatas)
                                                          │
                                                          ▼
  INSERT … SELECT das internas da janela sem resultado (UNRECONCILED_INTERNAL, 1 query)
                                                          │
                                                          ▼
  estatísticas ─▶ run COMPLETED ─▶ ReconciliationCompletedEvent (alerta se > 5%)
```

**Performance.** A memória fica limitada pelo tamanho do chunk, não do arquivo. Medido localmente com
`-Xmx512m` e um arquivo de 500.016 linhas (48 MB), cada combinação num PostgreSQL novo (uma execução cada):

| Chunk | `reWriteBatchedInserts` | Tempo do run |
|---|---|---|
| 1.000 | desligado | 105,1 s |
| 5.000 | desligado | 98,0 s |
| 1.000 | ligado | 45,4 s |
| **5.000** | **ligado** | **12,4 s** (configuração atual, processo com ~330 MB) |

Sozinho, o rewrite reduz o tempo pela metade e o chunk maior quase não muda nada. Juntos, caem 8,5×. A
explicação provável: sem rewrite, os ~500 mil `INSERT`s individuais dominam e o resto é ruído; com rewrite,
eles viram ~4 mil comandos, e o custo fixo por chunk (um `SELECT … IN`, um commit) passa a pesar, então 100
chunks em vez de 500 fazem diferença. O rewrite só é seguro aqui porque cada lote já chega sem ids repetidos.

**Logs (SLF4J).** O padrão é `INFO` e mostra só os marcos: run criado, iniciado e concluído (com duração e
contagens por categoria) e o seed. `WARN` sinaliza o que operações deve olhar: alerta de discrepância,
duplicatas ou linhas inválidas no arquivo, requests rejeitadas (400), fila cheia e relógio deslocado. `ERROR` cobre
falha de run e exceções inesperadas (que viram 500 sem vazar detalhes). Com
`--logging.level.br.com.marvin.api=DEBUG` aparece o detalhe do fluxo: request recebida, arquivo salvo e hash,
header lido, cada chunk (linhas, ids distintos, matches, inválidas, tempo) e cada linha rejeitada. Em `TRACE`,
a classificação de cada transação.

**Notificação (bônus, parcial).** Ao concluir, o run publica um `ReconciliationCompletedEvent` com contagens,
percentual e `alertTriggered`, através da porta `ReconciliationEventPublisher`. A implementação atual escreve
no log (WARN quando passa de 5%). Para Kafka, bastaria outro bean da porta publicando no tópico
`settlement.reconciliation.events` com chave `runId` (garante ordem por run) — o código de reconciliação não muda.
Ver "O que faria diferente em produção".

**Modelo de dados:** `internal_transaction`, `reconciliation_run` (com `referenceDate` = tempo de negócio e
`createdAt` = tempo de sistema), `reconciliation_result` (único por `run_id + transaction_id`, índices por
categoria e merchant) e `reconciliation_row_error`.

### Documentação da API

Base: `/api/v1/reconciliations`. Erros sempre em `application/problem+json`:
`{"status": 400, "title": "Invalid request", "detail": "referenceDate 2025-03-21 is in the future ...", "instance": "..."}`.

| Método e rota | Descrição | Sucesso | Erros |
|---|---|---|---|
| `POST /` — multipart: `file` (CSV), `referenceDate` (`YYYY-MM-DD`) | Cria um run e inicia a reconciliação | `202` + header `Location` + run | `400` data ausente/malformada/futura/> 90 dias, arquivo ausente/vazio, header inválido · `413` arquivo > 200 MB · `503` fila cheia |
| `GET /?page=0&size=20` | Lista runs, mais recentes primeiro | `200` página de runs | `400` paginação inválida |
| `GET /{runId}` | Status e metadados do run | `200` run | `404` |
| `GET /{runId}/results?category=&merchantId=&page=0&size=50` | Resultados filtrados e paginados (`size` ≤ 500). `category`: `MATCHED`, `MISMATCHED`, `UNRECONCILED_PROCESSOR`, `UNRECONCILED_INTERNAL` | `200` página de resultados | `400` categoria inválida · `404` · `409` run não `COMPLETED` |
| `GET /{runId}/statistics` | Totais, % e soma de valores por categoria, discrepância, alerta, quebra por merchant | `200` | `404` · `409` run não `COMPLETED` |

<details>
<summary>Exemplos de response</summary>

Run (`POST /` e `GET /{runId}`):
```json
{
  "id": "cf5b6142-58f6-4b1a-a7a0-17fd07a8fbd9", "status": "COMPLETED",
  "fileName": "settlement-example.csv", "fileSha256": "1ed5eb54...",
  "referenceDate": "2025-03-15", "windowStart": "2025-03-08T00:00:00Z", "windowEnd": "2025-03-16T00:00:00Z",
  "createdAt": "...", "startedAt": "...", "finishedAt": "...",
  "totalRows": 16, "invalidRows": 0, "duplicateRows": 1, "errorMessage": null
}
```

Resultado (`content[]` de `GET /{runId}/results`):
```json
{
  "transactionId": "b4c5d6e7-f8a9-0123-bcde-234567890bcd", "merchantId": "MERCH_002",
  "category": "MISMATCHED", "reason": "AMOUNT_MISMATCH",
  "processorAmount": 999.99, "internalAmount": 1050.00, "amountDifference": -50.01, "currency": "BRL",
  "processorStatus": "SETTLED", "internalStatus": "COMPLETED",
  "settledAt": "2025-03-15T18:00:00Z", "internalCreatedAt": "2025-03-15T17:55:00Z",
  "processorReference": "PS-2025-00001014", "duplicateCount": 1, "duplicateConflict": false
}
```
Envelope de paginação: `{"content": [...], "page": 0, "size": 50, "totalElements": 2, "totalPages": 1}`.

Estatísticas:
```json
{
  "runId": "...", "referenceDate": "2025-03-15", "totalTransactions": 20,
  "byCategory": [
    {"category": "MATCHED", "count": 13, "percentage": 65.00, "processorAmount": 4860.98, "internalAmount": 4860.99},
    {"category": "MISMATCHED", "count": 2, "percentage": 10.00, "processorAmount": 1174.99, "internalAmount": 1225.00},
    {"category": "UNRECONCILED_PROCESSOR", "count": 0, "percentage": 0.00, "processorAmount": 0, "internalAmount": 0},
    {"category": "UNRECONCILED_INTERNAL", "count": 5, "percentage": 25.00, "processorAmount": 0, "internalAmount": 3470.80}
  ],
  "discrepancyCount": 7, "discrepancyPercentage": 35.00, "alertThresholdPercentage": 5.0, "alertTriggered": true,
  "totalRows": 16, "invalidRows": 0, "duplicateRows": 1,
  "byMerchant": [{"merchantId": "MERCH_001", "total": 8, "byCategory": {"MATCHED": 6, "UNRECONCILED_INTERNAL": 2}}]
}
```
</details>

### O que faria diferente em produção

- **Kafka com transactional outbox:** gravar o evento numa tabela `outbox` na mesma transação que marca o run
  `COMPLETED` e publicar via relay/Debezium, para não perder nem inventar eventos. Schema em Avro com Schema Registry.
- **Armazenamento do arquivo:** hoje o upload vai para disco temporário local. Em produção: S3 (o arquivo
  original fica auditável e qualquer instância processa), e a fila de runs num broker em vez de um executor em memória.
- **Recuperação de runs:** se a instância cair no meio, o run fica `RUNNING` para sempre. Precisaria de lease/heartbeat
  e reprocessamento (o insert por `run_id + transaction_id` já é idempotente, o que facilita).
- **Run que falha** mantém os resultados parciais gravados (a API não os expõe, retorna `409`). Em produção:
  limpeza ou reprocessamento automático.
- **Volumes ainda maiores:** `COPY` do CSV para uma tabela de staging e classificação inteira em SQL
  (`FULL OUTER JOIN`), além de particionar `reconciliation_result` por data.
- **Segurança e operação:** autenticação (Spring Security/OAuth2), limite por cliente, métricas (Micrometer/Prometheus:
  duração do run, linhas/s, % de discrepância), tracing, e política de retenção dos resultados.
- **Idempotência do upload:** rejeitar ou avisar quando o mesmo `fileSha256` já foi reconciliado para a mesma `referenceDate`.
- **Seed:** desligado fora de ambientes de desenvolvimento.

### Tempo gasto

Aproximadamente **8 horas**, nesta ordem:

- leitura das specs em `docs/` e levantamento das ambiguidades;
- plano de implementação e configuração do projeto (toolchain, dependências, `CLAUDE.md`);
- schema, seed e regras de domínio com os testes unitários;
- leitura do CSV, orquestração em chunks, API e teste de integração;
- refatoração de camadas, troca de JPA por JDBC e logs;
- medição com 500 mil linhas e ajuste de chunk e `reWriteBatchedInserts`;
- documentação (README e plano) e revisão final.

### Ferramentas de IA utilizadas

**Claude Code** (app desktop) foi a única ferramenta de IA, usada como par de programação durante todo o desafio:

- **Leitura e planejamento:** analisar as specs, apontar as ambiguidades e montar o plano em
  [`docs/implementation-plan.md`](docs/implementation-plan.md), que serviu de roteiro e de registro das decisões.
- **Implementação e testes:** escrever o código e os testes a partir das regras do plano, rodando o build a cada etapa.
- **Refatoração dirigida:** as decisões de estrutura foram minhas e o Claude as aplicou: camadas com interfaces e
  `impl/`, `domain/` dividido por tipo, Spring JDBC no lugar de JPA, código sem comentários, logs por nível e `utils/`.
- **Verificação:** subir a aplicação, testar cada endpoint com curl, medir as combinações de chunk e rewrite e
  corrigir o que apareceu (a contagem do seed com o rewrite ligado, o relógio do profile `demo`).
- **Documentação:** redigir o README e material de estudo (fluxos com diagramas C4 e um guia de testes locais)
  para eu revisar e defender as decisões.

As regras que direcionaram a ferramenta estão versionadas em [`CLAUDE.md`](CLAUDE.md): fontes da verdade,
convenções de código, níveis de log, regras de dinheiro e tempo, testes obrigatórios e a proibição de commit sem
o meu pedido. Revisei e validei o código antes de commitar.

## Observações

- Você tem **7 dias** para completar o desafio.
- Valorizamos uma solução **completa, limpa e bem documentada** mais do que uma rica em features. Se o tempo estiver curto, reduza escopo, não qualidade.
- **Mantenha no repositório todos os arquivos de configuração de IA que você utilizou** (ex: `CLAUDE.md`, `.cursorrules`, `.github/copilot-instructions.md`, custom skills, prompts de sistema, ou qualquer outro arquivo de configuração de ferramentas de IA). Esses arquivos fazem parte da avaliação — queremos entender como você configura e direciona suas ferramentas.
- **Não inclua código malicioso no projeto.** É responsabilidade do candidato garantir que o repositório não contenha scripts ou dependências prejudiciais. Caso seja identificado qualquer código malicioso, o projeto será desconsiderado e não será avaliado.
- Após a entrega, faremos uma conversa técnica de ~45 minutos sobre sua implementação.
