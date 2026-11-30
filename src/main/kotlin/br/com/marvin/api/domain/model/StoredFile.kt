package br.com.marvin.api.domain.model

import java.nio.file.Path

data class StoredFile(
    val path: Path,
    val sizeBytes: Long,
    val sha256: String,
)
