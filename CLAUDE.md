# CLAUDE.md

Guia para o Claude Code trabalhar neste repositório. Este arquivo faz parte da entrega do desafio (o README
pede que as configurações de IA fiquem versionadas), então mantenha-o atualizado e honesto.

## O projeto

Settlement Reconciliation Service: recebe o CSV de liquidação do processador (PaySettler) + `referenceDate`,
compara com as transações internas no PostgreSQL e classifica cada transação em
`MATCHED`, `MISMATCHED`, `UNRECONCILED_PROCESSOR` ou `UNRECONCILED_INTERNAL`.

Fontes da verdade (leia antes de mexer em regra de negócio):
- `docs/domain-glossary.md` — categorias, tolerância, janela de 7 dias, `referenceDate`
- `docs/processor-api-spec.md` — formato do CSV, duplicatas, REVERSED
- `docs/architecture-notes.md` — volume (até 500k linhas) e alerta de 5%
- `docs/implementation-plan.md` — plano, decisões e resultado esperado das amostras

**Não altere** os arquivos de especificação em `docs/` nem `docs/sample-files/`. Se a spec for ambígua,
pare e pergunte; a decisão tomada vai para `docs/implementation-plan.md` e para o README ("Premissas e decisões").

## Comandos

O build exige JDK 25. Aponte `JAVA_HOME` para um JDK 25 local (ou deixe o Gradle baixar um via foojay).

```bash
./gradlew build                     # compila + testes (precisa do Docker para os de integração)
./gradlew test --tests '*Classifier*'
./gradlew bootRun                   # precisa do Postgres: docker-compose up -d
./gradlew bootRun --args='--spring.profiles.active=demo'   # relógio deslocado para 2025-03-20, para rodar as amostras
```

Rode `./gradlew build` antes de declarar uma tarefa concluída e reporte falhas com a saída real.

## Stack e convenções

- Kotlin 2.3, Spring Boot 4 (Spring MVC, Spring JDBC), Jackson 3 (`tools.jackson.*`), Liquibase, PostgreSQL 16.
- **Sem JPA/Hibernate**: acesso a dados com `NamedParameterJdbcTemplate` e SQL explícito nos repositórios.
- Pacote base `br.com.marvin.api`:
  - `controller/` — endpoints REST e `ApiExceptionHandler` (Problem Details, RFC 9457).
  - `service/` — orquestração e regras (`ReconciliationService`, `ReconciliationProcessor`, `TransactionClassifier`, ...).
  - `repository/` — SQL via JDBC, um repositório por tabela.
  - `csv/`, `config/`, `seed/` — leitura do arquivo, beans/propriedades, carga inicial.
  - `domain/` — só tipos, divididos em `enums/`, `model/`, `dto/response/`, `event/`, `exception/`.
  - `utils/` — extensões e funções genéricas sem regra de negócio (JDBC, arquivo, tempo). Antes de criar um
    helper privado numa classe, veja se ele é genérico o bastante para morar aqui, e se a stdlib já não o tem.
- Uma classe por arquivo; o nome do arquivo é o nome da classe.
- **Sem comentários no código.** Nomes claros substituem comentários; o raciocínio vai para o README ou o plano.
- **Logs SLF4J** (`private val log = LoggerFactory.getLogger(javaClass)`; Lombok `@Slf4j` não funciona em Kotlin),
  sempre com placeholders `{}`, nunca concatenação:
  - `INFO`: só marcos do fluxo (run criado/iniciado/concluído com resumo, seed). Nada por linha ou por chunk.
  - `DEBUG`: detalhe do fluxo (requests, chunks, linhas rejeitadas, consultas). `TRACE`: por transação.
  - `WARN`: algo que operações deve olhar (alerta, duplicatas, linhas inválidas, 400, fila cheia).
  - `ERROR`: falhas, sempre com a exceção como último argumento. Não logue e relance a mesma exceção.
- **Dinheiro é sempre `BigDecimal`**; comparação com `compareTo`, nunca `==`/`equals` nem `Double`.
- **Tempo:** sempre UTC, sempre via `Clock` injetado. Nunca `LocalDate.now()` / `Instant.now()` sem `Clock`.
- No JDBC, `Instant` é enviado como `OffsetDateTime` em UTC (o driver do PostgreSQL não mapeia `Instant`).
- Injeção por construtor; `data class` imutáveis em `domain/`; evite `!!` no código de produção.
- Nada de carregar o CSV inteiro em memória: leitura em streaming, processamento em chunks, inserts em batch.
- Schema só por changeset Liquibase (`src/main/resources/db/changelog/`).
- Não adicione dependências sem necessidade clara; justifique as novas no commit.

## Testes

- Toda regra de negócio nova vem com teste unitário (JUnit 5 + `kotlin-test`), sem subir contexto Spring.
- Casos de borda obrigatórios: diferença de exatamente 0,01, janela nas duas pontas, `referenceDate` em 90/91 dias,
  duplicatas, REVERSED.
- Integração com Testcontainers (Postgres 16); o cenário das amostras tem o resultado esperado em
  `docs/implementation-plan.md` §3. Se esse teste quebrar, a regra mudou: investigue antes de ajustar o teste.
- A collection em `postman/` é o roteiro manual do avaliador. Ao mudar um endpoint, um campo de resposta ou
  uma mensagem de erro, atualize as requests e as asserções dela.

## Fluxo de trabalho

- Trabalhe na branch `feat/settlement-reconciliation`; commits em Conventional Commits
  (`feat:`, `fix:`, `test:`, `docs:`, `chore:`).
- Não faça commit, push nem PR sem o pedido explícito do usuário.
- Ao terminar uma etapa, atualize o checklist em `docs/implementation-plan.md`.
- Explique as decisões com o raciocínio: o candidato precisa defendê-las numa conversa técnica.
