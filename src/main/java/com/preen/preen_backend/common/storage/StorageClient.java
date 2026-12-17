package com.preen.preen_backend.common.storage;


import java.io.InputStream;

/**
 * 파일 저장소. storage.type 값에 따라 로컬 디스크(LocalDiskStorageClient) 또는 S3(S3StorageClient)를 쓴다.
 * DB에는 URL이 아니라 저장소 안의 key만 저장하고, 화면에 내려줄 때 urlFor로 URL을 만든다.
 */
public interface StorageClient {

    /**
     * @param key         저장소 안의 상대 경로 (예: images/2026/11/uuid.jpg)
     * @param content     파일 내용
     * @param size        파일 크기 (바이트)
     * @param contentType MIME 타입
     * @return 저장한 key
     */
    String store(String key, InputStream content, long size, String contentType);

    void delete(String key);

    /**
     * DB에 저장된 값을 화면에서 쓸 수 있는 URL로 바꾼다.
     * 샘플 사진 경로(/images/...)나 예전에 저장된 전체 URL(http...)은 그대로 돌려준다.
     */
    String urlFor(String storedValue);

    /**
     * 프론트가 보낸 이미지 값(업로드 응답 URL, key, 샘플 경로)을 DB에 저장할 값으로 바꾼다.
     * 이 저장소가 발급한 URL이면 key만 남긴다. 업로드한 사진 key(images/...)만 받고,
     * 그 밖의 값(외부 주소, 예시 사진 경로 등)은 BusinessException(StorageErrorCode.INVALID_IMAGE)으로 막는다.
     */
    String toKey(String value);
}
