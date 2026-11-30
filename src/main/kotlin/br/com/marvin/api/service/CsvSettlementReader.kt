package br.com.marvin.api.service

import br.com.marvin.api.domain.model.CsvRow
import java.io.InputStream

interface CsvSettlementReader {

    fun <T> read(input: InputStream, block: (Sequence<CsvRow>) -> T): T

    fun validateHeader(input: InputStream)
}
