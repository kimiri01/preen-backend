package com.preen.preen_backend;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.simpleName;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/**
 * AGENTS.md의 백엔드 규칙 중 도구로 검사할 수 있는 것을 테스트로 확인합니다. (ArchUnit)
 * DB 없이 컴파일된 클래스만 읽어서 검사하므로 ./gradlew test 에서 함께 실행됩니다.
 * 규칙을 어긴 코드가 있으면 테스트가 실패하고, 실패 메시지에 어느 클래스·필드인지 나옵니다.
 */
class ArchitectureTest {

	private static final String BASE = "com.preen.preen_backend";

	private static JavaClasses classes;

	@BeforeAll
	static void importClasses() {
		// 테스트 코드는 빼고 실제 코드(src/main)만 검사합니다.
		classes = new ClassFileImporter()
				.withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
				.importPackages(BASE);
	}

	@Test
	@DisplayName("common 패키지는 기능 패키지(accommodation, auth, reservation 등)를 import하지 않는다")
	void commonDoesNotDependOnFeatures() {
		noClasses()
				.that().resideInAPackage(BASE + ".common..")
				.should().dependOnClassesThat(resideInAPackage(BASE + "..")
						.and(not(resideInAPackage(BASE + ".common..")))
						.and(not(simpleName("PreenBackendApplication"))))
				.because("common은 모든 기능이 같이 쓰는 코드라서 특정 기능에 의존하면 안 됩니다 (AGENTS.md 1. 패키지 구조)")
				.check(classes);
	}

	@Test
	@DisplayName("기능 패키지끼리 서로 import하는 순환이 없다 (예: reservation → payment → reservation)")
	void featuresAreFreeOfCycles() {
		slices()
				.matching(BASE + ".(*)..")
				.should().beFreeOfCycles()
				.because("순환이 있으면 Bean끼리 서로 주입받는 순간 서버가 켜지지 않습니다. "
						+ "반대 방향이 필요하면 인터페이스를 받는 쪽 기능에 두고 다른 기능이 구현합니다 (AGENTS.md 1. 패키지 구조)")
				.check(classes);
	}

	@Test
	@DisplayName("Entity의 enum 필드에는 @Enumerated(EnumType.STRING)이 붙어 있다")
	void enumFieldsAreStoredAsString() {
		fields()
				.that().areDeclaredInClassesThat().areAnnotatedWith(Entity.class)
				.and().areNotStatic()
				.and(haveEnumType())
				.should(beAnnotatedWithEnumeratedString())
				.because("빼먹으면 순서 번호(0, 1, 2)가 저장되어 VARCHAR 컬럼과 맞지 않습니다 (AGENTS.md 5. 상태값은 enum으로)")
				.allowEmptyShould(true)
				.check(classes);
	}

	@Test
	@DisplayName("@Entity는 entity 패키지에 둔다")
	void entitiesResideInEntityPackage() {
		classes()
				.that().areAnnotatedWith(Entity.class)
				.should().resideInAPackage("..entity..")
				.because("모든 기능의 Entity 폴더 이름을 entity/로 통일합니다 (AGENTS.md 1. 패키지 구조)")
				.check(classes);
	}

	@Test
	@DisplayName("새 코드에서는 ResponseStatusException 대신 BusinessException + ErrorCode를 쓴다 (기존 숙소 코드는 예외)")
	void newCodeUsesBusinessException() {
		noClasses()
				.that().resideOutsideOfPackage(BASE + ".accommodation..")
				.and().doNotHaveFullyQualifiedName(BASE + ".common.exception.GlobalExceptionHandler")
				.should().dependOnClassesThat().areAssignableTo(ResponseStatusException.class)
				.because("오류 응답 형식을 GlobalExceptionHandler의 ErrorCode 방식으로 통일합니다 (AGENTS.md 4. 예외 처리)")
				.check(classes);
	}

	// ===== 검사 도우미 =====

	private static DescribedPredicate<JavaField> haveEnumType() {
		return DescribedPredicate.describe("enum 타입 필드", field -> field.getRawType().isEnum());
	}

	private static ArchCondition<JavaField> beAnnotatedWithEnumeratedString() {
		return new ArchCondition<>("@Enumerated(EnumType.STRING)이 붙어 있어야 한다") {
			@Override
			public void check(JavaField field, ConditionEvents events) {
				boolean isString = field.tryGetAnnotationOfType(Enumerated.class)
						.map(enumerated -> enumerated.value() == EnumType.STRING)
						.orElse(false);
				if (!isString) {
					events.add(SimpleConditionEvent.violated(field,
							field.getFullName() + " 에 @Enumerated(EnumType.STRING)이 없습니다"));
				}
			}
		};
	}
}
