package br.com.marvin.api.domain.exception

class ReconciliationBusyException : RuntimeException("Too many reconciliations in progress, retry later")
