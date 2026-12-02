import com.android.build.api.artifact.SingleArtifact
import java.util.Properties
import javax.xml.parsers.DocumentBuilderFactory

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.baselineprofile)
}

val keystore: Properties? = rootProject.file("key.properties").takeIf { it.exists() }?.let { file ->
    Properties().apply { file.inputStream().use(::load) }
}

android {
    namespace = "com.khovakrishnapilato.pixelpaper"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.khovakrishnapilato.pixelpaper"
        minSdk = 36
        targetSdk = 37
        // Above the last build of the Flutter app, or Play would refuse the update.
        versionCode = 26120101
        versionName = "1.0.0"
        buildConfigField("boolean", "SAMPLES", "false")
    }

    androidResources {
        localeFilters += "en"
    }

    signingConfigs {
        keystore?.let { props ->
            create("release") {
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
                storeFile = props.getProperty("storeFile")?.let(::file)
                storePassword = props.getProperty("storePassword")
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        debug {
            // Lives next to the Play Store app instead of fighting it over the signature.
            applicationIdSuffix = ".debug"
        }
        release {
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            // Every phone with Android 16 is 64-bit.
            ndk.abiFilters += "arm64-v8a"
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // The release build to look at: same code, same shrinking, installed next to the real app.
        create("preview") {
            initWith(getByName("release"))
            // The emulator too.
            ndk.abiFilters += "x86_64"
            applicationIdSuffix = ".preview"
            matchingFallbacks += "release"
        }
        // To show around: the preview build with sample sheets already on the table.
        create("demo") {
            initWith(getByName("preview"))
            applicationIdSuffix = ".demo"
            buildConfigField("boolean", "SAMPLES", "true")
            matchingFallbacks += "release"
        }
        // The builds the benchmark plugin adds must never be installed over the real app either.
        configureEach {
            if (name.startsWith("benchmark") || name.startsWith("nonMinified")) {
                applicationIdSuffix = ".benchmark"
                ndk.abiFilters += "x86_64"
            }
        }
    }

    // The sheets of the web guide: drawn by a program, not photographs of real documents.
    sourceSets.named("demo") { assets.directories.add("../site/public/sheets") }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        warningsAsErrors = true
        abortOnError = true
        checkAllWarnings = true
        checkTestSources = true
        // Dependencies are pinned on purpose: a new release must not break an old commit.
        disable += listOf("NewerVersionAvailable", "GradleDependency", "AndroidGradlePluginVersion")
    }

    packaging {
        resources.excludes +=
            setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/*.version", "/kotlin/**", "DebugProbesKt.bin")
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        // The tests open SQLite through its own native library.
        unitTests.all { it.jvmArgs("--enable-native-access=ALL-UNNAMED") }
    }
}

kotlin {
    compilerOptions {
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
        )
    }
}

// A bundle exists only to be uploaded: refuse to sign one with the debug key.
if (keystore == null) {
    tasks.matching { it.name == "bundleRelease" }.configureEach {
        doFirst { throw GradleException("key.properties is missing: Play would reject this bundle.") }
    }
}

room3 {
    schemaDirectory("$projectDir/schemas")
}

baselineProfile {
    saveInSrc = true
    dexLayoutOptimization = true
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.viewmodel.navigation3)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.room.runtime)
    implementation(libs.room.paging)
    implementation(libs.sqlite.framework)
    implementation(libs.paging.runtime)
    implementation(libs.paging.compose)
    implementation(libs.datastore.preferences)
    implementation(libs.camera.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.compose)
    implementation(libs.camera.lifecycle)
    implementation(libs.exifinterface)
    implementation(libs.ink.brush)
    implementation(libs.ink.rendering)
    implementation(libs.ink.strokes)
    implementation(libs.coil.compose)
    implementation(libs.coroutines.android)
    implementation(libs.serialization.core)
    implementation(libs.profileinstaller)
    ksp(libs.room.compiler)
    lintChecks(libs.compose.lints)
    baselineProfile(project(":benchmark"))

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.sqlite.bundled.jvm)
}

/** What the finished app may weigh, ask for and expose. Anything more fails the build. */
abstract class CheckBudgets : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val manifest: RegularFileProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val apks: DirectoryProperty

    @get:Input
    abstract val maxApkBytes: Property<Long>

    @get:Input
    abstract val permissions: SetProperty<String>

    @get:Input
    abstract val exported: SetProperty<String>

    @get:OutputFile
    abstract val marker: RegularFileProperty

    @TaskAction
    fun check() {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val root = factory.newDocumentBuilder().parse(manifest.get().asFile).documentElement

        fun names(vararg tags: String) = tags.flatMap { tag ->
            val nodes = root.getElementsByTagName(tag)
            List(nodes.length) { nodes.item(it) as org.w3c.dom.Element }
        }

        val asked = names("uses-permission", "uses-permission-sdk-23").map { it.getAttributeNS(ANDROID, "name") }
        val open = names("activity", "activity-alias", "service", "receiver", "provider")
            .filter { it.getAttributeNS(ANDROID, "exported") == "true" }
            .map { it.getAttributeNS(ANDROID, "name") }
        val problems = buildList {
            (asked - permissions.get()).forEach { add("permission not allowed: $it") }
            (open - exported.get()).forEach { add("component open to other apps: $it") }
            apks.get().asFileTree.matching { include("**/*.apk") }.forEach {
                if (it.length() >
                    maxApkBytes.get()
                ) {
                    add("${it.name} is ${it.length()} bytes, over ${maxApkBytes.get()}")
                }
            }
        }
        if (problems.isNotEmpty()) throw GradleException("Over budget:\n" + problems.joinToString("\n"))
        marker.get().asFile.writeText("ok\n")
    }

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"
    }
}

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val check = tasks.register<CheckBudgets>("checkBudgets") {
            group = "verification"
            description = "Fails when the release APK is too large, asks for too much or exposes too much."
            manifest = variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)
            apks = variant.artifacts.get(SingleArtifact.APK)
            maxApkBytes = 6L * 1024 * 1024
            permissions = setOf(
                "android.permission.CAMERA",
                "com.khovakrishnapilato.pixelpaper.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
            )
            exported = setOf(
                "com.khovakrishnapilato.pixelpaper.MainActivity",
                // Guarded by DUMP: only the system and adb can reach it, to install the baseline profile.
                "androidx.profileinstaller.ProfileInstallReceiver",
            )
            marker = layout.buildDirectory.file("budgets/passed")
        }
        tasks.named("check") { dependsOn(check) }
    }
}
