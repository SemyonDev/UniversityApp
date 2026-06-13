import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Pure JVM module - a plain Kotlin module lets the compiler enforce the domain layer's
// freedom from Android, and skips the Android toolchain.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_11)
    }
}

dependencies {
    // Kotlin + coroutines (for Flow). The only DI touch is the framework-agnostic javax.inject
    // annotation, so use cases carry @Inject constructors and Hilt builds them downstream.
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.javax.inject)

    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.kotlinx.coroutines.test)
}
