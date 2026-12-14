package com.preen.preen_backend.auth.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// 패스워드리스 등록 정보입니다. qr은 앱으로 스캔할 QR 이미지(Base64)이고 terms는 유효 시간(초)입니다.
// pushConnectorUrl·pushConnectorToken은 쓰지 않으므로(WebSocket 포트 미개방) 받지 않습니다.
@JsonIgnoreProperties(ignoreUnknown = true)
public record PasswordlessRegisterResponse(
        String qr,
        String corpId,
        String registerKey,
        Integer terms,
        String serverUrl) {}
