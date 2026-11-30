package br.com.marvin.api.domain.exception

class InvalidPaginationException(maxSize: Int) :
    RuntimeException("page must be >= 0 and size between 1 and $maxSize")
