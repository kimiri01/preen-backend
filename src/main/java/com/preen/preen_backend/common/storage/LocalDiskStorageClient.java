package com.preen.preen_backend.common.storage;


import com.preen.preen_backend.common.exception.BusinessException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** 서버 폴더에 파일을 저장한다. 로컬 개발용이며 storage.type=local(기본값)일 때만 켜진다. */
@Component
@ConditionalOnProperty(name = "storage.type", havingValue = "local", matchIfMissing = true)
public class LocalDiskStorageClient implements StorageClient {

    private final Path rootDir;
    private final String baseUrl;

    public LocalDiskStorageClient(StorageProperties properties){
        this.rootDir = Path.of(properties.localRootDir()).toAbsolutePath().normalize();
        this.baseUrl = properties.baseUrl().replaceAll("/+$", "");
    }
    @Override
    public String store(String key, InputStream content, long size, String contentType) {
        Path target = resolve(key);
        try {
            Files.createDirectories(target.getParent());
            Files.copy(content, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            //500 서버 에러 발생 시에는 예외 객체 e를 서버 로그에 남깁니다.
            throw new BusinessException(StorageErrorCode.STORE_FAILED, e);
        }
        return key;
    }

    public Path rootDir(){ return rootDir; }

    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException e) {
            throw new BusinessException(StorageErrorCode.STORE_FAILED, e);
        }
    }

    @Override
    public String urlFor(String storedValue) {
        if (storedValue == null || storedValue.startsWith("/") || storedValue.startsWith("http")) {
            return storedValue;
        }
        return publicPrefix() + storedValue;
    }

    /** 이 서버의 업로드 URL이면 key만 남기고, 저장할 수 없는 값이면 INVALID_IMAGE로 막는다. */
    @Override
    public String toKey(String value) {
        String key = value != null && value.startsWith(publicPrefix())
                ? value.substring(publicPrefix().length())
                : value;
        return ImageKeyRule.requireStorable(key);

    }

    private String publicPrefix() {
        return baseUrl + StorageProperties.PUBLIC_PATH + "/";
    }

    /** 저장 폴더 밖을 가리키는 키(../ 등)는 거부한다. */
    private Path resolve(String key) {
        Path target = rootDir.resolve(key).normalize();
        if (!target.startsWith(rootDir) || target.equals(rootDir)) {
            throw new BusinessException(StorageErrorCode.INVALID_KEY);
        }
        return target;
    }
}
