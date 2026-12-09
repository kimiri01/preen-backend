package com.preen.preen_backend.payment.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.payment.toss")
public record TossPaymentProperties(String secretKey) {}
