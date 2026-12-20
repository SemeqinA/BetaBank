plugins {
	kotlin("jvm") version "2.3.21"
	kotlin("plugin.spring") version "2.3.21"
	id("org.springframework.boot") version "4.1.2"
	id("io.spring.dependency-management") version "1.1.7"
}

group = "ru.coursework"
version = "0.0.1-SNAPSHOT"

tasks.withType<JavaCompile>().configureEach {
	options.release = 17
}

repositories {
	mavenCentral()
}

dependencies {
	implementation("org.springframework.boot:spring-boot-starter-flyway")
	implementation("org.springframework.boot:spring-boot-starter-jdbc")
	implementation("org.springframework.boot:spring-boot-starter-security")
	implementation("org.springframework.boot:spring-boot-starter-validation")
	implementation("org.springframework.boot:spring-boot-starter-webmvc")
	implementation("org.flywaydb:flyway-database-postgresql")
	implementation("org.jetbrains.kotlin:kotlin-reflect")
	implementation("tools.jackson.module:jackson-module-kotlin")
	runtimeOnly("org.postgresql:postgresql")
	testImplementation("org.springframework.boot:spring-boot-starter-flyway-test")
	testImplementation("org.springframework.boot:spring-boot-starter-jdbc-test")
	testImplementation("org.springframework.boot:spring-boot-starter-security-test")
	testImplementation("org.springframework.boot:spring-boot-starter-validation-test")
	testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
	testImplementation("org.jetbrains.kotlin:kotlin-test-junit5")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

kotlin {
	compilerOptions {
		jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
		freeCompilerArgs.addAll("-Xjsr305=strict", "-Xannotation-default-target=param-property", "-Xemit-jvm-type-annotations")
	}
}

tasks.withType<Test> {
	useJUnitPlatform()
}

// Each development checkout owns its certificate. No private keys in Git.
tasks.named<org.springframework.boot.gradle.tasks.run.BootRun>("bootRun") {
    val store = layout.buildDirectory.file("local/localhost.p12").get().asFile
    val keytool = File(System.getProperty("java.home"), "bin/keytool")
    doFirst {
        store.parentFile.mkdirs()
        if (!store.exists()) {
            check(ProcessBuilder(keytool.absolutePath, "-genkeypair", "-alias", "localhost",
                "-storetype", "PKCS12", "-keystore", store.absolutePath, "-storepass", "localdev",
                "-keyalg", "RSA", "-keysize", "2048", "-validity", "365", "-dname", "CN=localhost",
                "-ext", "SAN=DNS:localhost,IP:127.0.0.1").inheritIO().start().waitFor() == 0)
        }
        systemProperty("server.ssl.key-store", store.toURI().toString())
        systemProperty("server.ssl.key-store-password", "localdev")
        systemProperty("server.address", "127.0.0.1")
    }
}
