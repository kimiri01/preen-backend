package com.preen.preen_backend.common.storage;

import com.preen.preen_backend.common.security.SecurityRuleContributor;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;


@Component
public class StorageSecurityRule implements SecurityRuleContributor {
    /**
     * 업로드한 이미지를 인증 없이 내려준다.
     * 숙소·객실·리뷰 사진은 비로그인 손님도 봐야 하고, <img>는 토큰 헤더를 붙일 수 없기 때문이다.
     * 파일 이름은 추측할 수 없는 UUID이고, 업로드 때 이미지 형식만 저장하므로 공개해도 된다.
     * 주의: /uploads 아래에는 공개해도 되는 이미지만 둔다. 비공개 파일은 별도 인증 API로 내려준다.
     */
    @Override
    public String[] publicGetPaths() {
        return new String[] {"/uploads/**"};
    }


}
