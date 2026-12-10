package com.preen.preen_backend;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@ConfigurationPropertiesScan
@SpringBootApplication
public class PreenBackendApplication {

	/** 서버 시간대. LocalDateTime.now()와 화면 표시가 모두 한국 시간을 기준으로 한다. */
	private static final String SERVER_TIME_ZONE = "Asia/Seoul";

	public static void main(String[] args) {
		// 배포 서버(UTC)에서도 개발 PC와 같은 시각이 저장되도록 JVM 기본 시간대를 고정한다.
		TimeZone.setDefault(TimeZone.getTimeZone(SERVER_TIME_ZONE));
		SpringApplication.run(PreenBackendApplication.class, args);
	}

}
