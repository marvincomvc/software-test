package br.com.marvin.api.presentation.controller

import br.com.marvin.api.application.usecase.GetReconciliationRunUseCase
import br.com.marvin.api.application.usecase.ReconcileSettlementsCommand
import br.com.marvin.api.application.usecase.ReconcileSettlementsUseCase
import br.com.marvin.api.application.usecase.ReconciliationRunFilter
import br.com.marvin.api.domain.entity.ReconciliationCategory
import br.com.marvin.api.presentation.dto.ReconciliationRunResponse
import br.com.marvin.api.presentation.dto.ReconciliationStatisticsResponse
import br.com.marvin.api.presentation.exception.ErrorResponse
import br.com.marvin.api.presentation.mapper.toResponse
import br.com.marvin.api.presentation.mapper.toStatisticsResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile
import java.time.LocalDate
import java.util.UUID

@Tag(
    name = "Reconciliation",
    description = "Endpoints para upload de arquivo de liquidação, execução de reconciliação e consulta de resultados"
)
@RestController
@RequestMapping("/api/v1/reconciliation")
class ReconciliationController(
    private val reconcileSettlementsUseCase: ReconcileSettlementsUseCase,
    private val getReconciliationRunUseCase: GetReconciliationRunUseCase
) {

    @Operation(
        summary = "Executa reconciliação",
        description = """
            Recebe o arquivo CSV do processador PaySettler e a data de referência correspondente.

            **Processo:**
            1. Valida a `referenceDate` (obrigatória, não pode ser futura nem > 90 dias no passado)
            2. Armazena o arquivo CSV no S3
            3. Deduplica linhas com o mesmo `transaction_id` (bug conhecido do processador)
            4. Busca transações internas criadas na janela `[referenceDate - 7 dias, referenceDate]`
            5. Categoriza cada transação como MATCHED, MISMATCHED, UNRECONCILED_PROCESSOR ou UNRECONCILED_INTERNAL
            6. Publica evento Kafka com resumo do run (com alerta se discrepância > 5%)
        """
    )
    @ApiResponses(
        ApiResponse(
            responseCode = "200",
            description = "Reconciliação executada com sucesso",
            content = [Content(schema = Schema(implementation = ReconciliationRunResponse::class))]
        ),
        ApiResponse(
            responseCode = "400",
            description = """
                Requisição inválida. Possíveis causas:
                - `referenceDate` ausente ou em formato incorreto (esperado: YYYY-MM-DD)
                - `referenceDate` é uma data futura
                - `referenceDate` é mais antiga que 90 dias
                - Arquivo CSV malformado
            """,
            content = [Content(schema = Schema(implementation = ErrorResponse::class))]
        ),
        ApiResponse(
            responseCode = "409",
            description = "Já existe uma reconciliação concluída para esta `referenceDate`",
            content = [Content(schema = Schema(implementation = ErrorResponse::class))]
        )
    )
    @PostMapping("/run", consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    fun runReconciliation(
        @Parameter(
            description = "Data de referência do arquivo no formato YYYY-MM-DD (UTC). Deve ser o 'dia do PaySettler' ao qual o CSV se refere — não a data de upload.",
            required = true,
            example = "2025-03-15"
        )
        @RequestParam referenceDate: String,

        @Parameter(
            description = "Arquivo CSV do processador (encoding UTF-8, separador vírgula). Colunas obrigatórias: `transaction_id`, `merchant_id`, `amount`, `currency`, `settled_at`, `processor_reference`, `status`.",
            required = true
        )
        @RequestParam("file") file: MultipartFile
    ): ResponseEntity<ReconciliationRunResponse> {
        val command = ReconcileSettlementsCommand(
            referenceDate = LocalDate.parse(referenceDate),
            fileName = file.originalFilename ?: "settlement.csv",
            csvContent = file.inputStream.bufferedReader(Charsets.UTF_8).readText()
        )
        return ResponseEntity.ok(reconcileSettlementsUseCase.execute(command).toResponse())
    }

    @Operation(
        summary = "Consulta resultado de uma reconciliação",
        description = """
            Retorna o resultado completo de um run identificado pelo seu UUID.

            Suporta filtragem opcional das entradas por categoria e/ou merchant.
            O resumo estatístico (`statistics`) é sempre calculado sobre o conjunto filtrado.
        """
    )
    @ApiResponses(
        ApiResponse(
            responseCode = "200",
            description = "Run encontrado — retorna resultado completo com entradas (possivelmente filtradas) e estatísticas",
            content = [Content(schema = Schema(implementation = ReconciliationRunResponse::class))]
        ),
        ApiResponse(
            responseCode = "400",
            description = "Valor inválido para o filtro `category` (valores aceitos: MATCHED, MISMATCHED, UNRECONCILED_PROCESSOR, UNRECONCILED_INTERNAL)",
            content = [Content(schema = Schema(implementation = ErrorResponse::class))]
        ),
        ApiResponse(
            responseCode = "404",
            description = "Run não encontrado para o ID informado"
        )
    )
    @GetMapping("/results/{id}")
    fun getResult(
        @Parameter(description = "UUID do run de reconciliação", required = true, example = "550e8400-e29b-41d4-a716-446655440000")
        @PathVariable id: UUID,

        @Parameter(
            description = "Filtra entradas por categoria. Valores aceitos: `MATCHED`, `MISMATCHED`, `UNRECONCILED_PROCESSOR`, `UNRECONCILED_INTERNAL`.",
            example = "MISMATCHED"
        )
        @RequestParam(required = false) category: String?,

        @Parameter(
            description = "Filtra entradas pelo identificador do merchant.",
            example = "MERCH_001"
        )
        @RequestParam(required = false) merchantId: String?
    ): ResponseEntity<ReconciliationRunResponse> {
        val filter = ReconciliationRunFilter(
            category = category?.let { ReconciliationCategory.valueOf(it.uppercase()) },
            merchantId = merchantId
        )
        val run = getReconciliationRunUseCase.execute(id, filter)
            ?: return ResponseEntity.notFound().build()
        return ResponseEntity.ok(run.toResponse())
    }

    @Operation(
        summary = "Estatísticas detalhadas de uma reconciliação",
        description = """
            Retorna métricas completas do run: contagem e percentual por categoria,
            soma total das divergências de valor e flag de alerta.

            O campo `alertRequired` é `true` quando a taxa de discrepância
            (MISMATCHED + UNRECONCILED) supera **5%** do total — nesse caso
            um evento é publicado no tópico Kafka `settlement.reconciliation.events`.
        """
    )
    @ApiResponses(
        ApiResponse(
            responseCode = "200",
            description = "Estatísticas calculadas com sucesso",
            content = [Content(schema = Schema(implementation = ReconciliationStatisticsResponse::class))]
        ),
        ApiResponse(
            responseCode = "404",
            description = "Run não encontrado para o ID informado"
        )
    )
    @GetMapping("/results/{id}/statistics")
    fun getStatistics(
        @Parameter(description = "UUID do run de reconciliação", required = true, example = "550e8400-e29b-41d4-a716-446655440000")
        @PathVariable id: UUID
    ): ResponseEntity<ReconciliationStatisticsResponse> {
        val run = getReconciliationRunUseCase.execute(id)
            ?: return ResponseEntity.notFound().build()
        return ResponseEntity.ok(run.toStatisticsResponse())
    }
}
