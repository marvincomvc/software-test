package br.com.marvin.api.utils

import java.time.Duration

fun elapsedMillisSince(startNanos: Long): Long = Duration.ofNanos(System.nanoTime() - startNanos).toMillis()
