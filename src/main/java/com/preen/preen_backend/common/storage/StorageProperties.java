package com.preen.preen_backend.common.storage;


import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

import java.time.Duration;

/**
 * @param type            저장 방식. local(서버 폴더, 로컬 개발용) 또는 s3(AWS S3, 배포용)
 * @param localRootDir    로컬 디스크 저장 폴더
 * @param baseUrl         로컬 저장 시 반환 URL의 앞부분 (예: http://localhost:8080)
 * @param maxImageSize    이미지 한 장의 최대 크기
 * @param s3Bucket        S3 버킷 이름 (type=s3일 때 필수)
 * @param s3Region        S3 리전
 * @param presignedUrlTtl S3 사진 조회용 임시 URL의 유효 시간
 */
@ConfigurationProperties(prefix = "storage")
public record StorageProperties(
    @DefaultValue("local") String type,
    @DefaultValue("./uploads") String localRootDir,
    @DefaultValue("http://localhost:8080") String baseUrl,
    @DefaultValue("5MB") DataSize maxImageSize,
    @DefaultValue("") String s3Bucket,
    @DefaultValue("ap-northeast-2") String s3Region,
    @DefaultValue("60m") Duration presignedUrlTtl
){

    /** 업로드 파일을 내려주는 URL 경로. */
    public static final String PUBLIC_PATH = "/uploads";
}
