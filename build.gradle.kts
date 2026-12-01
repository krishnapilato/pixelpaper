import org.jetbrains.kotlin.gradle.dsl.KotlinVersion
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

buildscript {
    dependencies {
        // AGP brings a Kotlin compiler of its own; this pins the newest stable one.
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:${libs.versions.kotlin.get()}")
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.baselineprofile) apply false
    alias(libs.plugins.spotless)
}

spotless {
    kotlin {
        target("*/src/**/*.kt")
        targetExclude("**/generated/**")
        ktlint(libs.versions.ktlint.get())
    }
    kotlinGradle {
        target("*.gradle.kts", "*/*.gradle.kts")
        ktlint(libs.versions.ktlint.get())
    }
}

// One set of compiler rules for every module: a warning is an error, unused included.
subprojects {
    tasks.withType<KotlinCompile>().configureEach {
        compilerOptions {
            languageVersion = KotlinVersion.KOTLIN_2_4
            allWarningsAsErrors = !providers.gradleProperty("lenient").isPresent
            extraWarnings = true
            progressiveMode = true
            // Room writes these in the code it generates; nothing of ours may have them, and ktlint checks it.
            freeCompilerArgs.addAll(
                "-Xwarning-level=REDUNDANT_VISIBILITY_MODIFIER:disabled",
                "-Xwarning-level=CAN_BE_VAL:disabled",
            )
        }
    }
}
