package br.com.marvin.api.domain.exception

open class DomainException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)