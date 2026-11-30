package br.com.marvin.api.utils

import java.sql.ResultSet
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

fun Instant.toOffsetDateTime(): OffsetDateTime = atOffset(ZoneOffset.UTC)

fun ResultSet.getInstant(column: String): Instant? =
    getObject(column, OffsetDateTime::class.java)?.toInstant()

fun ResultSet.getUuid(column: String): UUID = getObject(column, UUID::class.java)
