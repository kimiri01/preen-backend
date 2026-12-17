package com.preen.preen_backend.common.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.preen.preen_backend.common.exception.BusinessException;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

/** 로컬 저장소의 사진 값 → key 변환(toKey) 단위 테스트 */
class LocalDiskStorageClientTest {

    private static final String KEY = "images/2026/12/3f2b8c1e-9a4d-4e6f-8b2a-1c3d5e7f9a0b.jpg";

    private final LocalDiskStorageClient client = new LocalDiskStorageClient(new StorageProperties(
            "local", "./uploads", "http://localhost:8080", DataSize.ofMegabytes(5), "", "ap-northeast-2",
            Duration.ofMinutes(60)));

    @Test
    @DisplayName("이 서버의 업로드 URL이면 key만 남긴다")
    void uploadUrlToKey() {
        String url = client.urlFor(KEY);

        assertEquals(KEY, client.toKey(url));
    }

    @Test
    @DisplayName("업로드 key는 그대로 받는다")
    void keepUploadedKey() {
        assertEquals(KEY, client.toKey(KEY));
    }

    @Test
    @DisplayName("외부 주소, 예시 사진 경로, 형식이 다른 key, 상위 경로는 INVALID_IMAGE")
    void rejectOtherValues() {
        for (String value : new String[] {
                "https://evil.example/a.jpg",
                "/images/stays/private-house-3.jpg",
                "images/a.jpg",
                "images/2026/12/../../../etc/passwd",
                "/images/../secret.jpg"}) {
            BusinessException e = assertThrows(BusinessException.class, () -> client.toKey(value));
            assertEquals(StorageErrorCode.INVALID_IMAGE, e.getErrorCode());
        }
    }
}
