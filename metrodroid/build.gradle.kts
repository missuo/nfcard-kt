import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    compilerOptions {
        freeCompilerArgs.addAll("-Xexpect-actual-classes", "-Xjdk-release=17")
        optIn.addAll(
            "kotlin.ExperimentalUnsignedTypes",
            "kotlinx.serialization.ExperimentalSerializationApi",
        )
        // This is Metrodroid's code, kept close to the original
        suppressWarnings.set(true)
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.serialization.protobuf)
            api(libs.kotlinx.datetime)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        jvmTest.dependencies {
            implementation(kotlin("test-junit"))
        }
    }
}

// Card dumps that are not in this repository, see README.md. Tests without their dump are skipped.
val cardDumps = providers.gradleProperty("cardDumps").orNull?.split(',').orEmpty()

tasks.named<Test>("jvmTest") {
    systemProperty("user.language", "en")
    systemProperty("user.country", "US")
    classpath += files(cardDumps)
}
