package br.com.marvin.api.controller.handler

import br.com.marvin.api.domain.exception.InvalidPaginationException
import br.com.marvin.api.domain.exception.InvalidReferenceDateException
import br.com.marvin.api.domain.exception.InvalidSettlementFileException
import br.com.marvin.api.domain.exception.ReconciliationBusyException
import br.com.marvin.api.domain.exception.RunNotCompletedException
import br.com.marvin.api.domain.exception.RunNotFoundException
import jakarta.servlet.http.HttpServletRequest
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler

@RestControllerAdvice
class ApiExceptionHandler : ResponseEntityExceptionHandler() {

    private val log = LoggerFactory.getLogger(javaClass)

    @ExceptionHandler(
        InvalidReferenceDateException::class,
        InvalidSettlementFileException::class,
        InvalidPaginationException::class,
    )
    fun badRequest(e: RuntimeException, request: HttpServletRequest): ProblemDetail {
        log.warn("Bad request {} {}: {}", request.method, request.requestURI, e.message)
        return problem(HttpStatus.BAD_REQUEST, "Invalid request", e.message)
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException::class)
    fun typeMismatch(e: MethodArgumentTypeMismatchException, request: HttpServletRequest): ProblemDetail {
        val detail = "Invalid value '${e.value}' for parameter '${e.name}'"
        log.warn("Bad request {} {}: {}", request.method, request.requestURI, detail)
        return problem(HttpStatus.BAD_REQUEST, "Invalid parameter", detail)
    }

    @ExceptionHandler(RunNotFoundException::class)
    fun notFound(e: RunNotFoundException): ProblemDetail {
        log.debug(e.message)
        return problem(HttpStatus.NOT_FOUND, "Run not found", e.message)
    }

    @ExceptionHandler(RunNotCompletedException::class)
    fun notCompleted(e: RunNotCompletedException): ProblemDetail {
        log.debug(e.message)
        return problem(HttpStatus.CONFLICT, "Run not completed", e.message)
    }

    @ExceptionHandler(ReconciliationBusyException::class)
    fun busy(e: ReconciliationBusyException) = problem(HttpStatus.SERVICE_UNAVAILABLE, "Service busy", e.message)

    @ExceptionHandler(Exception::class)
    fun unexpected(e: Exception, request: HttpServletRequest): ProblemDetail {
        log.error("Unexpected error on {} {}", request.method, request.requestURI, e)
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Internal error", "Unexpected error, check the server logs")
    }

    private fun problem(status: HttpStatus, title: String, detail: String?): ProblemDetail =
        ProblemDetail.forStatusAndDetail(status, detail ?: title).apply { this.title = title }
}
