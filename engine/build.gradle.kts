// Pure Kotlin/JVM module: all zmanim and calendar logic, no Android dependencies,
// so it can be unit tested quickly and exhaustively.
plugins {
    kotlin("jvm")
}

// Bytecode level 17 to match Android's toolchain; builds on any JDK 17+.
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    // LGPL 2.1, used unmodified as a library.
    implementation("com.kosherjava:zmanim:3.1.0")
    testImplementation(kotlin("test"))
}

tasks.test { useJUnitPlatform() }
