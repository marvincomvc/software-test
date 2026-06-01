package br.com.marvin.api.infrastructure.storage

import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.Test
import software.amazon.awssdk.core.sync.RequestBody
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.HeadBucketRequest
import software.amazon.awssdk.services.s3.model.HeadBucketResponse
import software.amazon.awssdk.services.s3.model.NoSuchBucketException
import software.amazon.awssdk.services.s3.model.PutObjectRequest
import software.amazon.awssdk.services.s3.model.CreateBucketRequest
import software.amazon.awssdk.services.s3.model.PutObjectResponse
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class S3CsvStorageAdapterTest {

    private val s3Client = mockk<S3Client>()
    private val bucketName = "test-bucket"
    private val adapter = S3CsvStorageAdapter(s3Client, bucketName)

    @Test
    fun `should upload CSV content to S3 with correct key format`() {
        val requestSlot = slot<PutObjectRequest>()
        every { s3Client.putObject(capture(requestSlot), any<RequestBody>()) } returns PutObjectResponse.builder().build()

        val referenceDate = LocalDate.of(2025, 3, 15)
        adapter.store(referenceDate, "settlement.csv", "transaction_id,amount\ntx1,100.00")

        assertEquals(bucketName, requestSlot.captured.bucket())
        assertEquals("reconciliations/2025-03-15/settlement.csv", requestSlot.captured.key())
        assertEquals("text/csv", requestSlot.captured.contentType())
    }

    @Test
    fun `should return the S3 key after successful upload`() {
        every { s3Client.putObject(any<PutObjectRequest>(), any<RequestBody>()) } returns PutObjectResponse.builder().build()

        val key = adapter.store(LocalDate.of(2025, 3, 15), "settlement.csv", "content")

        assertEquals("reconciliations/2025-03-15/settlement.csv", key)
    }

    @Test
    fun `should return key even when S3 upload fails to avoid blocking reconciliation`() {
        every { s3Client.putObject(any<PutObjectRequest>(), any<RequestBody>()) } throws RuntimeException("S3 unavailable")

        val key = adapter.store(LocalDate.of(2025, 3, 15), "settlement.csv", "content")

        assertEquals("reconciliations/2025-03-15/settlement.csv", key)
    }

    @Test
    fun `should not fail initBucket when bucket already exists`() {
        every { s3Client.headBucket(any<HeadBucketRequest>()) } returns HeadBucketResponse.builder().build()

        adapter.initBucket()

        verify(exactly = 0) { s3Client.createBucket(any<CreateBucketRequest>()) }
    }

    @Test
    fun `should not fail initBucket when S3 is unreachable`() {
        every { s3Client.headBucket(any<HeadBucketRequest>()) } throws RuntimeException("Connection refused")

        adapter.initBucket()
        // no exception propagated
    }

    @Test
    fun `should build key with referenceDate and fileName`() {
        every { s3Client.putObject(any<PutObjectRequest>(), any<RequestBody>()) } returns PutObjectResponse.builder().build()

        val key = adapter.store(LocalDate.of(2025, 11, 3), "daily-report.csv", "data")

        assertTrue(key.contains("2025-11-03"))
        assertTrue(key.contains("daily-report.csv"))
    }
}
