package br.com.marvin.api.infrastructure.config

import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.s3.S3Client
import java.net.URI

@Configuration
class S3Config(
    @Value("\${aws.s3.endpoint}") private val endpoint: String,
    @Value("\${aws.s3.region:us-east-1}") private val region: String,
    @Value("\${aws.s3.access-key:test}") private val accessKey: String,
    @Value("\${aws.s3.secret-key:test}") private val secretKey: String
) {
    @Bean
    fun s3Client(): S3Client = S3Client.builder()
        .region(Region.of(region))
        .credentialsProvider(
            StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey))
        )
        .endpointOverride(URI.create(endpoint))
        .forcePathStyle(true)
        .build()
}
