package com.preen.preen_backend.common.storage;

import com.preen.preen_backend.common.exception.BusinessException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

@Service
public class ImageUploadService {
    /** 날짜·시각은 서버 시간대와 상관없이 한국 시간으로 계산한다. */
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");


    private final StorageClient storageClient;
    private final StorageProperties properties;
    private final Clock clock;

    public ImageUploadService(StorageClient storageClient, StorageProperties properties, Clock clock) {
        this.storageClient = storageClient;
        this.properties = properties;
        this.clock = clock;
    }

    /** 업로드 결과. key는 DB에 저장할 값, url은 미리보기용 주소다. */
    public record UploadedImage(String key, String url) {
    }

    /** 형식과 크기를 검사한 뒤 저장하고 key와 미리보기 URL을 돌려준다. */
    public UploadedImage upload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(StorageErrorCode.EMPTY_FILE);
        }
        if (file.getSize() > properties.maxImageSize().toBytes()) {
            throw new BusinessException(StorageErrorCode.IMAGE_TOO_LARGE);
        }
        ImageType type = detectType(file);

        LocalDate today = LocalDate.now(clock.withZone(KST));
        // 파일명은 서버가 만든다. 원본 파일명은 경로에 쓰지 않는다.
        String key = "images/%d/%02d/%s.%s".formatted(
                today.getYear(), today.getMonthValue(), UUID.randomUUID(), type.extension());
        try (InputStream in = file.getInputStream()) {
            String storedKey = storageClient.store(key, in, file.getSize(), type.contentType());
            return new UploadedImage(storedKey, storageClient.urlFor(storedKey));
        } catch (IOException e) {
            throw new BusinessException(StorageErrorCode.STORE_FAILED, e);
        }
    }

    private ImageType detectType(MultipartFile file) {
        byte[] header;
        try (InputStream in = file.getInputStream()) {
            header = in.readNBytes(ImageType.HEADER_LENGTH);
        } catch (IOException e) {
            throw new BusinessException(StorageErrorCode.STORE_FAILED, e);
        }
        return ImageType.detect(header)
                .orElseThrow(() -> new BusinessException(StorageErrorCode.UNSUPPORTED_IMAGE_TYPE));
    }
}
