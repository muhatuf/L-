import groovy.json.JsonSlurper
import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

// Firebase client settings for the community stories, generated at build time
// from a local google-services.json (gitignored: the repo is public) or, in CI,
// from FIREBASE_* environment variables. Without either, stories are disabled.
val firebaseConfigDir = layout.buildDirectory.dir("generated/firebase/kotlin")
val generateFirebaseConfig by tasks.registering {
    val candidates = listOf(
        rootProject.file("composeApp/google-services.json"),
        rootProject.file("legacy-android-app/google-services.json"),
    )
    inputs.files(candidates.filter { it.exists() })
    inputs.property("env", listOf("FIREBASE_PROJECT_ID", "FIREBASE_API_KEY", "FIREBASE_BUCKET", "FIREBASE_EMULATOR", "LHGO_DATA_URL")
        .joinToString { System.getenv(it) ?: "" })
    outputs.dir(firebaseConfigDir)
    doLast {
        var project = System.getenv("FIREBASE_PROJECT_ID") ?: ""
        var key = System.getenv("FIREBASE_API_KEY") ?: ""
        var bucket = System.getenv("FIREBASE_BUCKET") ?: ""
        // Where the app reads the pipeline output. Override only for local testing.
        val dataUrl = System.getenv("LHGO_DATA_URL") ?: "https://raw.githubusercontent.com/muhatuf/L-/data/"
        // Host of a local Firebase Emulator Suite (e.g. 10.0.2.2 from the Android
        // emulator). Only for testing: never set it for a build you hand out.
        val emulator = System.getenv("FIREBASE_EMULATOR") ?: ""
        candidates.firstOrNull { it.exists() }?.let { f ->
            @Suppress("UNCHECKED_CAST")
            val json = JsonSlurper().parse(f) as Map<String, Any?>
            val info = json["project_info"] as Map<String, Any?>
            val client = (json["client"] as List<Map<String, Any?>>).first()
            val apiKey = (client["api_key"] as List<Map<String, Any?>>).first()
            if (project.isEmpty()) project = info["project_id"] as String
            if (bucket.isEmpty()) bucket = info["storage_bucket"] as String
            if (key.isEmpty()) key = apiKey["current_key"] as String
        }
        val out = firebaseConfigDir.get().file("io/github/muhatuf/lhgo/data/FirebaseConfig.kt").asFile
        out.parentFile.mkdirs()
        val q = '"'
        out.writeText(
            listOf(
                "package io.github.muhatuf.lhgo.data",
                "",
                "internal object FirebaseConfig {",
                "    const val PROJECT_ID = $q$project$q",
                "    const val API_KEY = $q$key$q",
                "    const val BUCKET = $q$bucket$q",
                "    const val EMULATOR = $q$emulator$q",
                "    val enabled get() = PROJECT_ID.isNotEmpty() && API_KEY.isNotEmpty()",
                "}",
                "",
                "internal object DataConfig {",
                "    const val BASE_URL = $q$dataUrl$q",
                "}",
                "",
            ).joinToString(System.lineSeparator())
        )
    }
}

kotlin {
    androidTarget {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    sourceSets {
        commonMain {
            kotlin.srcDir(generateFirebaseConfig)
        }
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(libs.compose.icons.extended)
            implementation(libs.ktor.client.core)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.datetime)
            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor3)
            implementation(libs.maplibre.compose)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.glance.appwidget)
            implementation(libs.androidx.work.runtime)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.kotlinx.coroutines.android)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        all {
            languageSettings.optIn("kotlin.time.ExperimentalTime")
        }
    }
}

// Release signing for Google Play. The upload key never enters git: locally it
// comes from keystore.properties (gitignored), on CI from LHGO_UPLOAD_* secrets.
// Without either, release builds are simply left unsigned.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun signingValue(prop: String, env: String): String? =
    keystoreProps.getProperty(prop)?.takeIf { it.isNotBlank() } ?: System.getenv(env)?.takeIf { it.isNotBlank() }
val uploadStoreFile = signingValue("storeFile", "LHGO_UPLOAD_STORE_FILE")

android {
    namespace = "io.github.muhatuf.lhgo"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "io.github.muhatuf.lhgo"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 2
        versionName = "2.0.0"
    }
    signingConfigs {
        if (uploadStoreFile != null) {
            create("upload") {
                storeFile = rootProject.file(uploadStoreFile)
                storePassword = signingValue("storePassword", "LHGO_UPLOAD_STORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "LHGO_UPLOAD_KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "LHGO_UPLOAD_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        debug {
            // Lets a test build read a pipeline copy served from the dev machine.
            manifestPlaceholders["cleartext"] = "true"
        }
        release {
            isMinifyEnabled = false
            manifestPlaceholders["cleartext"] = "false"
            signingConfigs.findByName("upload")?.let { signingConfig = it }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }
}

// Bundled assets (the Big Shoulders typeface) live in commonMain/composeResources.
compose.resources {
    packageOfResClass = "io.github.muhatuf.lhgo.res"
    publicResClass = false
}
