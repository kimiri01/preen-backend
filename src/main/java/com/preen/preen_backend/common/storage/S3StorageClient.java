package com.preen.preen_backend.common.storage;

import com.preen.preen_backend.common.exception.BusinessException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.io.InputStream;
import java.net.URI;
import java.time.Duration;

/**
 * 비공개 S3 버킷에 파일을 저장한다. storage.type=s3일 때만 켜진다.
 * 업로드는 서버가 직접 PutObject로 올리고, 조회는 짧게 유효한 Presigned GET URL을 만들어 브라우저가 S3에서 바로 받게 한다.
 */
@Component
@ConditionalOnProperty(name = "storage.type", havingValue = "s3")
public class S3StorageClient implements StorageClient {

    private final S3Client s3Client;
    private final S3Presigner presigner;
    private final String bucket;
    private final Duration presignedUrlTtl;

    public S3StorageClient(S3Client s3Client, S3Presigner presigner, StorageProperties properties) {
        if (properties.s3Bucket() == null || properties.s3Bucket().isBlank()) {
            throw new IllegalStateException("storage.type=s3이면 storage.s3-bucket(S3_BUCKET)을 설정해야 합니다.");
        }
        this.s3Client = s3Client;
        this.presigner = presigner;
        this.bucket = properties.s3Bucket();
        this.presignedUrlTtl = properties.presignedUrlTtl();
    }

    @Override
    public String store(String key, InputStream content, long size, String contentType) {
        try {
            s3Client.putObject(request -> request.bucket(bucket).key(key).contentType(contentType),
                    RequestBody.fromInputStream(content, size));
        } catch (SdkException e) {
            throw new BusinessException(StorageErrorCode.STORE_FAILED, e);
        }
        return key;
    }

    @Override
    public void delete(String key) {
        try {
            s3Client.deleteObject(request -> request.bucket(bucket).key(key));
        } catch (SdkException e) {
            throw new BusinessException(StorageErrorCode.STORE_FAILED, e);
        }
    }

    @Override
    public String urlFor(String storedValue) {
        if (storedValue == null || storedValue.startsWith("/") || storedValue.startsWith("http")) {
            return storedValue;
        }
        return presigner.presignGetObject(request -> request
                        .signatureDuration(presignedUrlTtl)
                        .getObjectRequest(get -> get.bucket(bucket).key(storedValue)))
                .url()
                .toString();
    }


    /** 이 버킷의 S3 URL(Presigned URL포함)이면 key만 남기고, 저장할 수 없는 값이면 INVALID_IMAGE로 막는다. */
    @Override
    public String toKey(String value){
        return ImageKeyRule.requireStorable(stripThisBucketUrl(value));
    }

    /** 이 버킷의 S3 URL(Presigned URL 포함)이면 key만 남긴다. 예: https://버킷.s3.ap-northeast-2.amazonaws.com/images/a.jpg?X-Amz-... → images/a.jpg */
    private String stripThisBucketUrl(String value){
        if (value == null || !value.startsWith("https://")) {
            return value;
        }
        try {
            URI uri = URI.create(value);
            String host = uri.getHost();
            boolean isThisBucket = host != null && host.startsWith(bucket + ".s3.") && host.endsWith(".amazonaws.com");
            if (isThisBucket && uri.getPath() != null && uri.getPath().length() > 1) {
                return uri.getPath().substring(1);
            }
        } catch (IllegalArgumentException e) {
            return value;
        }
        return value;
    }
}
