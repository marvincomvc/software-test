package br.com.marvin.api.infrastructure.storage

import br.com.marvin.api.application.port.CsvStoragePort
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import software.amazon.awssdk.core.sync.RequestBody
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.CreateBucketRequest
import software.amazon.awssdk.services.s3.model.HeadBucketRequest
import software.amazon.awssdk.services.s3.model.NoSuchBucketException
import software.amazon.awssdk.services.s3.model.PutObjectRequest
import java.time.LocalDate
import jakarta.annotation.PostConstruct

@Component
class S3CsvStorageAdapter(
    private val s3Client: S3Client,
    @Value("\${aws.s3.bucket-name}") private val bucketName: String
) : CsvStoragePort {

    companion object {
        private val log = LoggerFactory.getLogger(S3CsvStorageAdapter::class.java)
    }

    @PostConstruct
    fun initBucket() {
        try {
            s3Client.headBucket(HeadBucketRequest.builder().bucket(bucketName).build())
        } catch (e: NoSuchBucketException) {
            s3Client.createBucket(CreateBucketRequest.builder().bucket(bucketName).build())
            log.info("Created S3 bucket: $bucketName")
        } catch (e: Exception) {
            log.warn("Could not verify S3 bucket '$bucketName': ${e.message}. Files may not be stored.")
        }
    }

    override fun store(referenceDate: LocalDate, fileName: String, content: String): String {
        val key = "reconciliations/$referenceDate/$fileName"
        return try {
            s3Client.putObject(
                PutObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .contentType("text/csv")
                    .build(),
                RequestBody.fromString(content)
            )
            log.info("Stored CSV at s3://$bucketName/$key")
            key
        } catch (e: Exception) {
            log.error("Failed to store CSV in S3 (key=$key): ${e.message}")
            key
        }
    }
}
