package com.preen.preen_backend.common.storage;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * S3 클라이언트 설정. storage.type=s3일 때만 켜진다.
 * 자격 증명은 AWS SDK 기본 순서로 찾는다: ECS에서는 Task 역할(ecsTaskRole), 로컬에서는 AWS_PROFILE.
 * Access Key를 코드나 설정 파일에 넣지 않는다.
 */
@Configuration
@ConditionalOnProperty(name = "storage.type", havingValue = "s3")
public class S3Config {

    @Bean(destroyMethod = "close")
    public S3Client s3Client(StorageProperties properties) {
        return S3Client.builder()
                .region(Region.of(properties.s3Region()))
                .build();
    }

    @Bean(destroyMethod = "close")
    public S3Presigner s3Presigner(StorageProperties properties) {
        return S3Presigner.builder()
                .region(Region.of(properties.s3Region()))
                .build();
    }
}
