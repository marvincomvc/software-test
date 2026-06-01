package br.com.marvin.api.presentation.dto

import io.swagger.v3.oas.annotations.media.Schema
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.*

@Schema(description = "Resultado completo de um run de reconciliação")
data class ReconciliationRunResponse(
    @Schema(description = "Identificador único do run", example = "550e8400-e29b-41d4-a716-446655440000")
    val id: UUID,

    @Schema(description = "Data de referência do arquivo (dia do PaySettler)", example = "2025-03-15")
    val referenceDate: LocalDate,

    @Schema(description = "Nome do arquivo CSV enviado", example = "settlement-2025-03-15.csv")
    val fileName: String,

    @Schema(
        description = "Chave do arquivo no S3 (null se o upload falhou)",
        example = "reconciliations/2025-03-15/settlement-2025-03-15.csv",
        nullable = true
    )
    val storageKey: String?,

    @Schema(
        description = "Status do run",
        example = "COMPLETED",
        allowableValues = ["IN_PROGRESS", "COMPLETED", "FAILED"]
    )
    val status: String,

    @Schema(description = "Timestamp de início do processamento")
    val startedAt: Instant,

    @Schema(description = "Timestamp de fim do processamento (null se ainda em andamento)", nullable = true)
    val finishedAt: Instant?,

    @Schema(description = "Resumo quantitativo por categoria")
    val statistics: ReconciliationSummary,

    @Schema(description = "Lista detalhada de todas as entradas reconciliadas")
    val entries: List<ReconciliationEntryResponse>
)

@Schema(description = "Contagem de transações por categoria de reconciliação")
data class ReconciliationSummary(
    @Schema(description = "Total de transações processadas (CSV deduplicado + internas da janela)", example = "150")
    val total: Int,

    @Schema(description = "Transações com valores iguais ou diferença ≤ R$ 0,01", example = "120")
    val matched: Int,

    @Schema(description = "Transações com divergência de valor > R$ 0,01", example = "10")
    val mismatched: Int,

    @Schema(description = "Transações presentes no CSV sem correspondência interna", example = "12")
    val unreconciledProcessor: Int,

    @Schema(description = "Transações internas (janela 7 dias) ausentes no CSV", example = "8")
    val unreconciledInternal: Int
)

@Schema(description = "Entrada individual de reconciliação")
data class ReconciliationEntryResponse(
    @Schema(
        description = "Identificador compartilhado entre o sistema interno e o processador",
        example = "a1b2c3d4-e5f6-7890-abcd-ef1234567890"
    )
    val transactionId: String,

    @Schema(description = "Identificador do merchant", example = "MERCH_001", nullable = true)
    val merchantId: String?,

    @Schema(
        description = "Categoria da reconciliação",
        example = "MATCHED",
        allowableValues = ["MATCHED", "MISMATCHED", "UNRECONCILED_PROCESSOR", "UNRECONCILED_INTERNAL"]
    )
    val category: String,

    @Schema(
        description = "Valor reportado pelo processador (null para UNRECONCILED_INTERNAL)",
        example = "250.00",
        nullable = true
    )
    val processorAmount: BigDecimal?,

    @Schema(
        description = "Valor registrado internamente (null para UNRECONCILED_PROCESSOR)",
        example = "250.00",
        nullable = true
    )
    val internalAmount: BigDecimal?,

    @Schema(
        description = "Diferença absoluta entre os valores (presente apenas em MISMATCHED)",
        example = "50.01",
        nullable = true
    )
    val difference: BigDecimal?,

    @Schema(
        description = "Status da liquidação no processador",
        example = "SETTLED",
        allowableValues = ["SETTLED", "REVERSED"],
        nullable = true
    )
    val processorStatus: String?
)

@Schema(description = "Estatísticas detalhadas de um run de reconciliação com percentuais e alertas")
data class ReconciliationStatisticsResponse(
    @Schema(description = "ID do run consultado", example = "550e8400-e29b-41d4-a716-446655440000")
    val runId: UUID,

    @Schema(description = "Data de referência do run", example = "2025-03-15")
    val referenceDate: LocalDate,

    @Schema(description = "Total de entradas processadas", example = "150")
    val totalTransactions: Int,

    @Schema(description = "Quantidade de transações MATCHED", example = "120")
    val matchedCount: Int,

    @Schema(description = "Percentual de transações MATCHED sobre o total", example = "80.0")
    val matchedPercentage: Double,

    @Schema(description = "Quantidade de transações MISMATCHED", example = "10")
    val mismatchedCount: Int,

    @Schema(description = "Percentual de transações MISMATCHED sobre o total", example = "6.67")
    val mismatchedPercentage: Double,

    @Schema(description = "Quantidade de transações UNRECONCILED_PROCESSOR", example = "12")
    val unreconciledProcessorCount: Int,

    @Schema(description = "Percentual de UNRECONCILED_PROCESSOR sobre o total", example = "8.0")
    val unreconciledProcessorPercentage: Double,

    @Schema(description = "Quantidade de transações UNRECONCILED_INTERNAL", example = "8")
    val unreconciledInternalCount: Int,

    @Schema(description = "Percentual de UNRECONCILED_INTERNAL sobre o total", example = "5.33")
    val unreconciledInternalPercentage: Double,

    @Schema(description = "Soma das diferenças absolutas de todas as entradas MISMATCHED", example = "1250.75")
    val totalDiscrepancyAmount: BigDecimal,

    @Schema(description = "Taxa de discrepância: (MISMATCHED + UNRECONCILED) / total", example = "0.2")
    val discrepancyRate: Double,

    @Schema(description = "true quando discrepancyRate > 5% — dispara alerta via Kafka", example = "true")
    val alertRequired: Boolean
)
