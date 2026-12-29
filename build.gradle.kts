plugins {
	java
	id("org.springframework.boot") version "4.1.2"
	id("io.spring.dependency-management") version "1.1.7"
}

group = "com.biblioteca"
version = "0.0.1-SNAPSHOT"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(21)
	}
}

repositories {
	mavenCentral()
}

dependencyManagement {
	dependencies {
		dependency("com.fasterxml.jackson.core:jackson-databind:2.21.8")
		dependency("tools.jackson.core:jackson-databind:3.1.8")
	}
}

dependencies {

	implementation("org.springframework.boot:spring-boot-starter-webmvc")
	compileOnly("org.projectlombok:lombok")
	developmentOnly("org.springframework.boot:spring-boot-devtools")
	annotationProcessor("org.projectlombok:lombok")
	testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
	testImplementation("org.mockito:mockito-core")
	testImplementation("org.mockito:mockito-junit-jupiter")
	testCompileOnly("org.projectlombok:lombok")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
	testAnnotationProcessor("org.projectlombok:lombok")
    // Motor de persistencia (Spring Data JPA)
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    // Driver oficial para hablar con PostgreSQL
    runtimeOnly("org.postgresql:postgresql")
    // Migraciones versionadas del esquema (src/main/resources/db/migration)
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    // Herramientas de criptografía de Spring Security
    implementation("org.springframework.security:spring-security-crypto")

    // El motor completo de seguridad de Spring
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-validation")

    // Librería estándar de la industria para generar y leer Tokens JWT
    implementation("io.jsonwebtoken:jjwt-api:0.12.5")

    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.2.0")
    runtimeOnly("io.jsonwebtoken:jjwt-impl:0.12.6")
    runtimeOnly("io.jsonwebtoken:jjwt-jackson:0.12.5")
}



tasks.withType<Test> {
	useJUnitPlatform()
}
