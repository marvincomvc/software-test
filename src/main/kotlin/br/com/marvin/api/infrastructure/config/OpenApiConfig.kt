package br.com.marvin.api.infrastructure.config

import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.info.Contact
import io.swagger.v3.oas.models.info.Info
import io.swagger.v3.oas.models.servers.Server
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class OpenApiConfig {

    @Bean
    fun openApi(): OpenAPI = OpenAPI()
        .info(
            Info()
                .title("Settlement Reconciliation Service")
                .description(
                    """
                    Microsserviço de reconciliação financeira entre transações processadas pelo PaySettler
                    e os registros internos do sistema.

                    ## Categorias de reconciliação

                    | Categoria | Descrição |
                    |-----------|-----------|
                    | `MATCHED` | Transação encontrada em ambos os lados com diferença de valor ≤ R$ 0,01 |
                    | `MISMATCHED` | Transação encontrada em ambos os lados com diferença de valor > R$ 0,01 |
                    | `UNRECONCILED_PROCESSOR` | Presente no CSV do processador, mas sem correspondência interna |
                    | `UNRECONCILED_INTERNAL` | Presente nos registros internos (janela de 7 dias), mas ausente no CSV |

                    ## Regras de negócio

                    - A `referenceDate` deve estar no formato `YYYY-MM-DD`, em UTC.
                    - Não pode ser futura nem mais antiga que 90 dias.
                    - A janela de busca de transações internas é `[referenceDate - 7 dias, referenceDate]`.
                    - Linhas duplicadas no CSV (mesmo `transaction_id`) são deduplicadas automaticamente.
                    - Apenas uma reconciliação por `referenceDate` é permitida.
                    """.trimIndent()
                )
                .version("1.0.0")
                .contact(
                    Contact()
                        .name("Settlement Team")
                        .email("settlement@fintech.com")
                )
        )
        .addServersItem(Server().url("http://localhost:8080").description("Local"))
}
