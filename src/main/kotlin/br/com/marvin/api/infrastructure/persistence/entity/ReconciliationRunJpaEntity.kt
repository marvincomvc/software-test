package br.com.marvin.api.infrastructure.persistence.entity

import br.com.marvin.api.domain.entity.RunStatus
import jakarta.persistence.CascadeType
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.OneToMany
import jakarta.persistence.Table
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

@Entity
@Table(name = "reconciliation_run")
class ReconciliationRunJpaEntity(
    @Id
    val id: UUID,

    @Column(name = "reference_date", nullable = false)
    val referenceDate: LocalDate,

    @Column(name = "file_name", nullable = false)
    val fileName: String,

    @Column(name = "storage_key")
    val storageKey: String?,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    val status: RunStatus,

    @Column(name = "started_at", nullable = false)
    val startedAt: Instant,

    @Column(name = "finished_at")
    val finishedAt: Instant?
) {
    @OneToMany(mappedBy = "run", cascade = [CascadeType.ALL], fetch = FetchType.LAZY, orphanRemoval = true)
    val entries: MutableList<ReconciliationEntryJpaEntity> = mutableListOf()
}
