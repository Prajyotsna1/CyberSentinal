import java.net.URI
import java.util.Properties
import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.parcelize)
}

// --- Firebase config -------------------------------------------------------------------------
// Instead of the google-services Gradle plugin, read app/google-services.json here and emit the same
// string resources the plugin would (FirebaseApp auto-initialises from them). Without the file the
// app still builds and runs exactly as before: login is skipped and cloud backup stays off.
val googleServicesJson = file("google-services.json")
val firebaseValues: Map<String, String> = if (googleServicesJson.exists()) {
    @Suppress("UNCHECKED_CAST")
    val root = groovy.json.JsonSlurper().parse(googleServicesJson) as Map<String, Any?>
    val projectInfo = root["project_info"] as Map<String, Any?>
    val clients = root["client"] as List<Map<String, Any?>>
    val client = clients.firstOrNull {
        val info = (it["client_info"] as Map<String, Any?>)["android_client_info"] as Map<String, Any?>
        info["package_name"] == "com.example.scamcallmonitor"
    } ?: throw GradleException("google-services.json has no Android app with package com.example.scamcallmonitor")
    val apiKey = ((client["api_key"] as List<Map<String, Any?>>).first()["current_key"]).toString()
    val oauthClients = (client["oauth_client"] as? List<Map<String, Any?>>).orEmpty() +
        ((((client["services"] as? Map<String, Any?>)?.get("appinvite_service") as? Map<String, Any?>)
            ?.get("other_platform_oauth_client")) as? List<Map<String, Any?>>).orEmpty()
    // Fallback: newer Firebase consoles may leave the web client out of the json; then put
    // google.webClientId=...apps.googleusercontent.com in local.properties (Auth -> Google -> Web SDK configuration).
    val localWebClientId = rootProject.file("local.properties").takeIf { it.exists() }?.let { f ->
        Properties().apply { f.inputStream().use { load(it) } }.getProperty("google.webClientId")
    }?.trim().orEmpty()
    val webClientId = oauthClients.firstOrNull { it["client_type"].toString() == "3" }?.get("client_id")?.toString()
        ?: localWebClientId
    mapOf(
        "google_app_id" to (client["client_info"] as Map<String, Any?>)["mobilesdk_app_id"].toString(),
        "gcm_defaultSenderId" to projectInfo["project_number"].toString(),
        "google_api_key" to apiKey,
        "google_crash_reporting_api_key" to apiKey,
        "project_id" to projectInfo["project_id"].toString(),
        "google_storage_bucket" to (projectInfo["storage_bucket"] ?: "").toString(),
        "default_web_client_id" to webClientId,
    )
} else emptyMap()

val scrcpyVersion = "4.0"
val scrcpyServerUrl = "https://github.com/Genymobile/scrcpy/releases/download/v$scrcpyVersion/scrcpy-server-v$scrcpyVersion"
val scrcpyServerSha256 = "84924bd564a1eb6089c872c7521f968058977f91f5ff02514a8c74aff3210f3a"
val scrcpyServerAssetName = "scrcpy-server"
val scrcpyDownloadDir = layout.buildDirectory.dir("generated/scrcpy/assets")

abstract class DownloadAssetTask : DefaultTask() {
    @get:Input
    abstract val url: Property<String>

    @get:Input
    abstract val sha256: Property<String>

    @get:Input
    abstract val assetName: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun download() {
        val targetFile = outputDir.get().file(assetName.get()).asFile

        if (targetFile.exists() && calculateSha256(targetFile).equals(sha256.get(), ignoreCase = true)) {
            logger.info("${assetName.get()} is already up-to-date.")
            return
        }

        targetFile.parentFile.mkdirs()
        logger.lifecycle("Downloading ${assetName.get()}...")

        URI(url.get()).toURL().openStream().use { input ->
            targetFile.outputStream().use { output ->
                input.copyTo(output)
            }
        }

        val actualHash = calculateSha256(targetFile)
        if (!actualHash.equals(sha256.get(), ignoreCase = true)) {
            targetFile.delete()
            throw GradleException("SHA256 mismatch! Expected ${sha256.get()} but got $actualHash")
        }
    }

    private fun calculateSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            var bytesRead = input.read(buffer)
            while (bytesRead != -1) {
                digest.update(buffer, 0, bytesRead)
                bytesRead = input.read(buffer)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

val downloadScrcpyServer = tasks.register<DownloadAssetTask>("downloadScrcpyServer") {
    url.set(scrcpyServerUrl)
    sha256.set(scrcpyServerSha256)
    assetName.set(scrcpyServerAssetName)
    outputDir.set(scrcpyDownloadDir)
}

android {
    namespace = "com.example.scamcallmonitor"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.scamcallmonitor"
        minSdk = 31
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.0"

        buildConfigField("String", "SCRCPY_VERSION", "\"$scrcpyVersion\"")
        buildConfigField("String", "SCRCPY_SERVER_SHA256", "\"$scrcpyServerSha256\"")
        buildConfigField("String", "SCRCPY_SERVER_ASSET_NAME", "\"$scrcpyServerAssetName\"")
        buildConfigField("boolean", "FIREBASE_CONFIGURED", firebaseValues.isNotEmpty().toString())
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${firebaseValues["default_web_client_id"] ?: ""}\"")
        firebaseValues.forEach { (name, value) -> resValue("string", name, value) }

        ndk {
            abiFilters.add("arm64-v8a")
        }
        externalNativeBuild {
            cmake {
                arguments("-DANDROID_STL=c++_shared", "-DCMAKE_BUILD_TYPE=Release")
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    buildTypes {
        debug {
            externalNativeBuild {
                cmake {
                    arguments("-DCMAKE_BUILD_TYPE=Release")
                }
            }
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        aidl = true
        buildConfig = true
        resValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

// ShippedModelTest reads the bundled model file directly: re-run unit tests whenever it changes,
// otherwise Gradle treats them as up-to-date after a retrain.
tasks.withType<Test>().configureEach {
    inputs.file(layout.projectDirectory.file("src/main/assets/scam_model.json"))
        .withPropertyName("shippedScamModel")
        .withPathSensitivity(PathSensitivity.RELATIVE)
        .optional()
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(
            downloadScrcpyServer,
            DownloadAssetTask::outputDir
        )
    }
}

dependencies {
    // AndroidX Core & Lifecycle
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.appcompat)

    // Compose Core
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    // Compose Tooling
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    // Firebase (login + cloud database) and Google sign-in
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)
    implementation(libs.kotlinx.coroutines.play.services)

    // Shizuku
    implementation(libs.shizukuApi)
    implementation(libs.shizukuProvider)

    // Speech-to-Text (Vosk On-Device STT)
    implementation(libs.vosk.android)

    // Unit tests (offline scorer + OTP detector)
    testImplementation(libs.junit)
    // Real org.json for JVM tests (android.jar only has stubs)
    testImplementation(libs.org.json)
}
