plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    kotlinOptions.jvmTarget = "17"
}

dependencies {
    implementation(libs.okio)
    // Pure Kotlin/JVM: the similarity matcher for guide channels (domain.smart.SmartEpgMatcher).
    implementation(project(":core-domain"))
    testImplementation(libs.junit)
    testImplementation(libs.okio)

    // Test fixtures use only the parser module's public DTOs.

}
