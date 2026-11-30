package br.com.marvin.api.config

import org.slf4j.LoggerFactory
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.task.SyncTaskExecutor
import org.springframework.core.task.TaskExecutor
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor
import java.time.Clock
import java.time.Duration
import java.time.ZoneOffset

@Configuration
@EnableConfigurationProperties(ReconciliationProperties::class)
class ApplicationConfig(private val properties: ReconciliationProperties) {

    private val log = LoggerFactory.getLogger(javaClass)

    @Bean
    fun clock(): Clock {
        val fixedDate = properties.clock.fixedDate ?: return Clock.systemUTC()
        val systemClock = Clock.systemUTC()
        val shift = Duration.between(systemClock.instant(), fixedDate.atTime(12, 0).toInstant(ZoneOffset.UTC))
        log.warn("Application clock shifted to start at {} 12:00 UTC (reconciliation.clock.fixed-date). Do not use in production.", fixedDate)
        return Clock.offset(systemClock, shift)
    }

    @Bean
    fun reconciliationExecutor(): TaskExecutor {
        if (!properties.async) {
            log.info("Reconciliation runs will be processed synchronously (reconciliation.async=false)")
            return SyncTaskExecutor()
        }
        log.debug("Reconciliation executor: {} threads, queue capacity {}", EXECUTOR_THREADS, EXECUTOR_QUEUE_CAPACITY)
        return ThreadPoolTaskExecutor().apply {
            corePoolSize = EXECUTOR_THREADS
            maxPoolSize = EXECUTOR_THREADS
            queueCapacity = EXECUTOR_QUEUE_CAPACITY
            setThreadNamePrefix("reconciliation-")
            setWaitForTasksToCompleteOnShutdown(true)
            setAwaitTerminationSeconds(60)
        }
    }

    private companion object {
        const val EXECUTOR_THREADS = 2
        const val EXECUTOR_QUEUE_CAPACITY = 20
    }
}
