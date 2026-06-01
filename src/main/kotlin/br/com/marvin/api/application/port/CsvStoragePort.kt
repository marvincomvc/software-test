package br.com.marvin.api.application.port

import java.time.LocalDate

interface CsvStoragePort {
    fun store(referenceDate: LocalDate, fileName: String, content: String): String
}
