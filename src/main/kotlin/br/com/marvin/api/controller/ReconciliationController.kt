package br.com.marvin.api.controller

import br.com.marvin.api.domain.dto.response.PageResponse
import br.com.marvin.api.domain.dto.response.ResultResponse
import br.com.marvin.api.domain.dto.response.RunResponse
import br.com.marvin.api.domain.dto.response.StatisticsResponse
import br.com.marvin.api.domain.enums.ReconciliationCategory
import br.com.marvin.api.domain.exception.InvalidSettlementFileException
import br.com.marvin.api.service.ReconciliationService
import org.slf4j.LoggerFactory
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RequestPart
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile
import org.springframework.web.servlet.support.ServletUriComponentsBuilder
import java.util.UUID

@RestController
@RequestMapping("/api/v1/reconciliations")
class ReconciliationController(private val service: ReconciliationService) {

    private val log = LoggerFactory.getLogger(javaClass)

    @PostMapping(consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    fun upload(
        @RequestPart("file", required = false) file: MultipartFile?,
        @RequestParam("referenceDate", required = false) referenceDate: String?,
    ): ResponseEntity<RunResponse> {
        log.debug("Upload received: file={} size={} bytes referenceDate={}", file?.originalFilename, file?.size, referenceDate)
        if (file == null || file.isEmpty) {
            throw InvalidSettlementFileException("Part 'file' is required and must not be empty")
        }
        val fileName = file.originalFilename?.takeIf(String::isNotBlank) ?: DEFAULT_FILE_NAME
        val run = file.inputStream.use { service.startRun(fileName, it, referenceDate) }
        val location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(run.id).toUri()
        return ResponseEntity.accepted().location(location).body(RunResponse.from(run))
    }

    @GetMapping
    fun list(
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "20") size: Int,
    ): PageResponse<RunResponse> {
        log.debug("Listing runs page={} size={}", page, size)
        return PageResponse.from(service.listRuns(page, size), RunResponse::from)
    }

    @GetMapping("/{runId}")
    fun get(@PathVariable runId: UUID): RunResponse {
        log.debug("Fetching run {}", runId)
        return RunResponse.from(service.getRun(runId))
    }

    @GetMapping("/{runId}/results")
    fun results(
        @PathVariable runId: UUID,
        @RequestParam(required = false) category: ReconciliationCategory?,
        @RequestParam(required = false) merchantId: String?,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "50") size: Int,
    ): PageResponse<ResultResponse> {
        log.debug("Fetching results run={} category={} merchantId={} page={} size={}", runId, category, merchantId, page, size)
        return PageResponse.from(service.findResults(runId, category, merchantId, page, size), ResultResponse::from)
    }

    @GetMapping("/{runId}/statistics")
    fun statistics(@PathVariable runId: UUID): StatisticsResponse {
        log.debug("Fetching statistics run={}", runId)
        return StatisticsResponse.from(service.statistics(runId))
    }

    private companion object {
        const val DEFAULT_FILE_NAME = "settlement.csv"
    }
}
