package br.com.marvin.api.presentation.exception

import br.com.marvin.api.domain.exception.DomainException
import br.com.marvin.api.domain.exception.DuplicateReconciliationRunException
import br.com.marvin.api.domain.exception.InvalidReferenceDateException
import io.swagger.v3.oas.annotations.media.Schema
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import java.time.format.DateTimeParseException

@Schema(description = "Resposta de erro da API")
data class ErrorResponse(
    @Schema(description = "Mensagem descritiva do erro", example = "referenceDate cannot be in the future: 2099-01-01")
    val message: String
)

@RestControllerAdvice
class GlobalExceptionHandler {

    @ExceptionHandler(InvalidReferenceDateException::class)
    fun handleInvalidReferenceDate(ex: InvalidReferenceDateException): ResponseEntity<ErrorResponse> =
        ResponseEntity.badRequest().body(ErrorResponse(ex.message ?: "Invalid reference date"))

    @ExceptionHandler(DuplicateReconciliationRunException::class)
    fun handleDuplicateReconciliationRun(ex: DuplicateReconciliationRunException): ResponseEntity<ErrorResponse> =
        ResponseEntity.status(HttpStatus.CONFLICT).body(ErrorResponse(ex.message ?: "Duplicate reconciliation run"))

    @ExceptionHandler(DomainException::class)
    fun handleDomainException(ex: DomainException): ResponseEntity<ErrorResponse> =
        ResponseEntity.badRequest().body(ErrorResponse(ex.message ?: "Domain error"))

    @ExceptionHandler(DateTimeParseException::class)
    fun handleDateTimeParse(ex: DateTimeParseException): ResponseEntity<ErrorResponse> =
        ResponseEntity.badRequest().body(ErrorResponse("Invalid date format. Expected YYYY-MM-DD"))

    @ExceptionHandler(IllegalArgumentException::class)
    fun handleIllegalArgument(ex: IllegalArgumentException): ResponseEntity<ErrorResponse> =
        ResponseEntity.badRequest().body(ErrorResponse(ex.message ?: "Invalid request"))
}
