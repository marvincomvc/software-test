package br.com.marvin.api.service

import java.time.LocalDate

interface ReferenceDateValidator {

    fun validate(raw: String?): LocalDate
}
