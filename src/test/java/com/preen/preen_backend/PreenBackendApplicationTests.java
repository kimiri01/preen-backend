package com.preen.preen_backend;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 앱 전체를 실제로 띄워 보는 테스트. DB(RDS SSH 터널)와 Redis가 필요해서 integration 태그로 분리한다.
 * 기본 ./gradlew test와 GitHub Actions CI에서는 제외된다.
 * (integrationTest는 DB에 데이터를 저장하므로 공용 RDS를 가리킨 상태에서는 실행하지 않는다. AGENTS.md 참고)
 */
@Tag("integration")
@SpringBootTest
class PreenBackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
