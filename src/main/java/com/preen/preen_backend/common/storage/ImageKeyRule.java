package com.preen.preen_backend.common.storage;

import com.preen.preen_backend.common.exception.BusinessException;

import java.util.regex.Pattern;

/**
 * DB에 저장할 수 있는 이미지 값 규칙. 우리 저장소에 올린 사진 key만 받는다.
 */
public class ImageKeyRule {
    /** ImageUploadService가 만드는 key. 예 : images/2026/12/3f2b...jpg */
    private static final Pattern UPLOADED_KEY = Pattern.compile(
            "images/\\d{4}/\\d{2}/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png|gif|webp)");

    private ImageKeyRule() {
    }

    /** 저장할 수 있는 값이면 그대로 돌려주고, 외부 주소 같은 값은 INVALID_IMAGE로 막는다. */
    static String requireStorable(String key) {
        boolean isUploadedKey = key != null && UPLOADED_KEY.matcher(key).matches();
        if (!isUploadedKey) {
            throw new BusinessException(StorageErrorCode.INVALID_IMAGE);
        }
        return key;
    }
}
