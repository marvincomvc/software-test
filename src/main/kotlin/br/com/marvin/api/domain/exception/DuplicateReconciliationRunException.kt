package br.com.marvin.api.domain.exception

class DuplicateReconciliationRunException(referenceDate: String) :
    DomainException("A reconciliation run for referenceDate $referenceDate already exists")