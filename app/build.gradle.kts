import com.android.build.api.variant.HostTestBuilder
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Internal demo only. Keep its manifest, bytecode, app data and artifacts
// separate from the three offline variants, including ordinary Connected debug.
val accountSandbox = providers.gradleProperty("accountSandbox").orNull == "true"
val deviceCalls = providers.gradleProperty("deviceCalls").orNull == "true"
val pilotLan = providers.gradleProperty("pilotLan").orNull == "true"
// Opt-in combined Guard and Pilot build with the local SIM audio path.
val onPhoneTest = providers.gradleProperty("onPhoneTest").orNull == "true"
require(!onPhoneTest || (!deviceCalls && !accountSandbox))
if (onPhoneTest) layout.buildDirectory.set(layout.projectDirectory.dir("build/onPhone"))
require(!pilotLan || deviceCalls) { "Use -PdeviceCalls=true for a LAN Pilot" }
require(!deviceCalls || !accountSandbox) { "Use separate builds for device calls and account tests" }
val callPreviews = listOf("phone", "pilot")
androidComponents.beforeVariants { variant ->
    if ((onPhoneTest && variant.name != "guardDebug") ||
        (variant.flavorName in callPreviews && variant.buildType != "debug") ||
        (deviceCalls && variant.flavorName !in callPreviews)) {
        variant.enable = false
    } else if (!accountSandbox && variant.buildType == "release" &&
        variant.flavorName in listOf("standard", "connected", "guard")) {
        // Only the two direct APKs have completed shrinker qualification.
        if (variant.flavorName in listOf("standard", "connected")) {
            variant.isMinifyEnabled = true
            variant.shrinkResources = true
        }
        // M7 runs the checker and screening suites against the consumer release variants.
        variant.hostTests.getValue(HostTestBuilder.UNIT_TEST_TYPE).enable = true
    }
}
// Only the two direct-APK candidates enter production review. Debug builds
// keep their preview labels and use the existing local development key.
androidComponents.onVariants(androidComponents.selector().withBuildType("release")) { variant ->
    if (variant.flavorName in listOf("standard", "connected")) {
        val name = if (variant.flavorName == "standard") "1.31.0" else "1.31.0-connected"
        variant.outputs.forEach { it.versionName.set(name) }
    }
}
if (deviceCalls) layout.buildDirectory.set(layout.projectDirectory.dir(if (pilotLan) "build/lanCalls" else "build/deviceCalls"))
if (accountSandbox) {
    layout.buildDirectory.set(layout.projectDirectory.dir("build/accountSandbox"))
    androidComponents.beforeVariants { variant ->
        variant.enable = variant.name == "connectedDebug"
    }
}

android {
    namespace = "com.example.scamcallmonitor"
    compileSdk = 37

    ndkVersion = "28.2.13676358"
    externalNativeBuild.cmake {
        path = file("src/main/cpp/media/CMakeLists.txt")
        version = "3.22.1"
    }

    defaultConfig {
        applicationId = "com.example.scamcallmonitor"
        externalNativeBuild.cmake {
            targets += "cs_media"
            arguments += listOf("-DANDROID_STL=c++_static")
        }
        minSdk = 31
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = 56
        versionName = "1.31.0-dec-preview"
        ndk { abiFilters.add("arm64-v8a") }
    }

    flavorDimensions += "track"
    productFlavors {
        create("standard") {
            dimension = "track"
            isDefault = true
        }
        create("connected") {
            dimension = "track"
            applicationIdSuffix = if (accountSandbox) ".connected.sandbox" else ".connected"
            versionNameSuffix = "-connected"
        }
        create("guard") {
            dimension = "track"
            if (onPhoneTest) {
                applicationId = "dev.cybersentinel.transcript"
                versionCode = 59
                versionName = "1.31.0-onphone.4"
                buildConfigField("boolean", "DESKTOP_PAIRING", "false")
                externalNativeBuild.cmake.arguments += "-DCS_PILOT_LOG_PRIVACY=ON"
            } else {
                applicationIdSuffix = ".guard"
                versionName = "1.31.0-guard"
            }
        }
        create("lab") {
            dimension = "track"
            applicationIdSuffix = ".lab"
            versionNameSuffix = "-lab"
        }
        for (track in callPreviews) {
            create(track) {
                dimension = "track"
                applicationIdSuffix = if (deviceCalls) ".$track.device" else ".$track"
                when {
                    deviceCalls -> {
                        versionCode = if (track == "pilot") 56 else 47
                        versionName = if (track == "pilot") "1.31.0-dec-device-pilot" else "1.22.0-dec-device-$track"
                    }
                    track == "pilot" -> {
                        versionCode = 48
                        versionName = "1.23.0-dec-preview-pilot"
                    }
                    else -> {
                        versionCode = 45
                        versionName = "1.20.0-dec-preview-$track"
                    }
                }
                if (deviceCalls && track == "pilot") {
                    buildConfigField("boolean", "DESKTOP_PAIRING", (!pilotLan).toString())
                    externalNativeBuild.cmake.arguments += "-DCS_PILOT_LOG_PRIVACY=ON"
                }
            }
        }
    }

    if (accountSandbox) {
        sourceSets.getByName("debug").apply {
            kotlin.directories.add("src/accountSandbox/java")
            manifest.srcFile("src/accountSandbox/AndroidManifest.xml")
            res.srcDir("src/accountSandbox/res")
        }
        sourceSets.getByName("androidTest").kotlin.directories.add("src/accountSandboxTest/java")
    } else {
        sourceSets.getByName("main").kotlin.directories.add("src/accountOff/java")
    }

    if (onPhoneTest) {
        val inputsDir = rootProject.file("out/onphone/assets")
        sourceSets.getByName("debug").manifest.srcFile("src/pilotDevice/AndroidManifest.xml")
        sourceSets.maybeCreate("guardDebug").apply {
            manifest.srcFile("src/onPhone/AndroidManifest.xml")
            java.directories.add("src/onPhone/java")
            kotlin.directories.add("src/onPhone/kotlin")
            res.directories.add("src/onPhone/res")
            assets.directories.addAll(listOf(inputsDir.absolutePath, "src/lab/assets"))
        }
        buildTypes.getByName("debug").isDebuggable = false
        androidResources.noCompress += "bin"
        val verifyCallAssets by tasks.registering {
            inputs.dir(inputsDir)
            doLast {
                val expected = mapOf(
                    "tiny.bin" to "be07e048e1e599ad46341c8d2a135645097a538221678b7acdd1b1919c6e1b21",
                    "scrcpy-server" to "84924bd564a1eb6089c872c7521f968058977f91f5ff02514a8c74aff3210f3a"
                )
                check(inputsDir.list()?.toSet() == expected.keys)
                for ((name, hash) in expected) {
                    val sha = MessageDigest.getInstance("SHA-256")
                    inputsDir.resolve(name).inputStream().use { stream ->
                        val block = ByteArray(65536)
                        while (true) {
                            val count = stream.read(block)
                            if (count < 0) break
                            sha.update(block, 0, count)
                        }
                    }
                    check(sha.digest().joinToString("") { "%02x".format(it) } == hash)
                }
            }
        }
        tasks.named("preBuild") { dependsOn(verifyCallAssets) }
    }
    // Only Lab observes calls to interrupt simulations.
    for (track in listOf("standard", "connected", "guard").filterNot { onPhoneTest && it == "guard" } + callPreviews) {
        sourceSets.getByName(track).kotlin.directories.add("src/offlineUi/java")
    }
    for (track in callPreviews) {
        sourceSets.getByName(track).kotlin.directories.addAll(listOf("src/callPreview/java", "src/$track/preview"))
    }
    val packagePath = "com/example/scamcallmonitor"
    sourceSets.getByName("guard").kotlin.directories.addAll(listOf(
        "src/connected/java/$packagePath/screening", "src/connected/java/$packagePath/ui/settings",
        "src/phoneDevice/java", "src/sharedLive/java"))
    if (onPhoneTest) {
        sourceSets.getByName("guard").kotlin.directories.addAll(listOf(
            "src/pilot/java", "src/pilotDevice/java", "src/phone/java",
            "src/lab/java/$packagePath/lab", "src/lab/java/$packagePath/state"))
        sourceSets.maybeCreate("testGuard").kotlin.directories.addAll(listOf(
            "src/testPilot/java", "src/testPhone/java", "src/testLab/java", "src/pilotDeviceUnitTest/java"))
    } else {
        sourceSets.getByName("guard").kotlin.directories.add("src/guard/standalone")
    }
    for (track in listOf("guard", "phone")) {
        sourceSets.getByName(track).kotlin.directories.add("src/phoneCore/java")
    }
    for (track in listOf("guard", "pilot")) {
        sourceSets.getByName(track).kotlin.directories.add("src/sharedStream/java")
    }
    sourceSets.maybeCreate("testGuard").kotlin.directories.addAll(listOf(
        "src/testConnected/java/$packagePath/screening",
        "src/sharedLiveTest/java"))
    if (deviceCalls) {
        sourceSets.getByName("phone").kotlin.directories.add("src/phoneDevice/standalone")
        sourceSets.getByName("pilot").kotlin.directories.addAll(listOf("src/sharedLive/java", "src/pilotDevice/standalone"))
        sourceSets.maybeCreate("testPilot").kotlin.directories.add("src/sharedLiveTest/java")
        sourceSets.maybeCreate("testPilot").kotlin.directories.add("src/pilotDeviceUnitTest/java")
        for (track in callPreviews) {
            sourceSets.maybeCreate(track + "Debug").apply {
                val dir = "src/${track}Device"
                kotlin.directories.add("$dir/java")
                manifest.srcFile("$dir/AndroidManifest.xml")
                res.directories.add("$dir/res")
            }
            sourceSets.maybeCreate("androidTest" + track.replaceFirstChar { it.uppercase() })
                .kotlin.directories.add("src/${track}DeviceTest/java")
        }
        sourceSets.getByName("androidTestPilot").assets.directories.add("src/pilotDeviceTest/assets")
        sourceSets.getByName("androidTestPhone").apply {
            manifest.srcFile("src/phoneDeviceTest/AndroidManifest.xml")
            java.directories.add("src/phoneDeviceTest/fixture")
        }
        // The standalone phone APK exchanges WebRTC signaling directly over Wi-Fi.
        // Keep the desktop test certificates and trial grants out of this package.
        if (!pilotLan) {
            val host = rootProject.file("out/pilot-link/public")
            val staged = layout.buildDirectory.dir("generated/pilotHost").get().asFile
            val stagePilotHost by tasks.registering(Sync::class) {
                from(host) { include("pilot-host.pem", "pilot-origin.txt") }
                into(staged)
            }
            val verifyPilotHost by tasks.registering {
                dependsOn(stagePilotHost)
                doLast {
                    val cert = staged.resolve("pilot-host.pem")
                    val origin = staged.resolve("pilot-origin.txt")
                    check(cert.isFile && origin.isFile && host.resolve(cert.name).isFile && host.resolve(origin.name).isFile) {
                        "Run node scripts/pilot-pair.mjs init before building the device Pilot"
                    }
                    check(cert.readText().matches(Regex("""-----BEGIN CERTIFICATE-----[A-Za-z0-9+/=\r\n]+-----END CERTIFICATE-----\s*""")))
                    check(origin.readText().matches(Regex("""https://(10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)[0-9.]+:8643""")))
                    val certificate = cert.inputStream().use {
                        CertificateFactory.getInstance("X.509").generateCertificate(it)
                    }
                    (certificate as X509Certificate).checkValidity()
                }
            }
            tasks.matching { it.name == "prePilotDebugBuild" }.configureEach { dependsOn(verifyPilotHost) }
            sourceSets.getByName("pilot").assets.directories.add(staged.absolutePath)
        }
    } else {
        sourceSets.getByName("phone").kotlin.directories.add("src/callsOff/java")
        // The countdown rehearsal must never share a binary with a call provider.
        sourceSets.getByName("pilot").kotlin.directories.add("src/pilotShadow/java")
        sourceSets.maybeCreate("testPilot").kotlin.directories.add("src/pilotShadowTest/java")
        sourceSets.maybeCreate("androidTestPilot").kotlin.directories.add("src/pilotShadowAndroidTest/java")
    }
    // Reuse the four synthetic WAVs, without compiling any Lab classes.
    sourceSets.getByName("pilot").assets.directories.add("src/lab/assets")

    // Only the instrumentation APK sees the same synthetic contrasts as the JVM runner.
    sourceSets.getByName("androidTest").assets.directories.add("src/test/resources/build53/messages")

    // Keep historical pure regression tests without packaging old clients or export paths.
    sourceSets.getByName("test").kotlin.directories.add("src/legacy/pure")

    // Optional self-contained offline build. The normal build keeps the
    // language models external and supports verified local imports.
    providers.gradleProperty("indicModels").orNull?.let { directory ->
        sourceSets.getByName("main").assets.directories.add(directory)
        androidResources.noCompress += "onnx"
    }

    buildTypes {
        release {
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
        aidl = false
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
    // Optional adjudicated evaluation file stays outside the APK and the default test inputs.
    providers.gradleProperty("coreEvaluation").orNull?.let { path ->
        val cases = rootProject.file(path)
        inputs.file(cases).withPropertyName("coreEvaluation")
        systemProperty("coreEvaluation", cases.absolutePath)
        testLogging.showStandardStreams = true
        outputs.doNotCacheIf("Independent evaluation") { true }
    }
    if (name.startsWith("testConnected")) {
        inputs.file(rootProject.file("backend/test/summary.json")).withPropertyName("summaryContract")
        if (providers.gradleProperty("accountEmulator").orNull == "true") {
            outputs.upToDateWhen { false }
            outputs.doNotCacheIf("Local account emulator") { true }
        } else {
            exclude("**/AccountEmulatorTest*.class")
        }
    }
    inputs.file(layout.projectDirectory.file("src/main/assets/scam_model.json"))
        .withPropertyName("shippedScamModel")
        .withPathSensitivity(PathSensitivity.RELATIVE)
        .optional()
}

// Check the native runtime separately. No OCR language data is bundled or downloaded at build time.
val ocrArtifact by configurations.creating {
    isCanBeConsumed = false
    isTransitive = false
}
val indicRuntime by configurations.creating {
    isCanBeConsumed = false
    isTransitive = false
}
val verifyIndicRuntime by tasks.registering {
    inputs.files(indicRuntime)
    doLast {
        val digest = MessageDigest.getInstance("SHA-256").digest(inputs.files.singleFile.readBytes())
        check(digest.joinToString("") { "%02x".format(it) } ==
            "8e8dbb412ed4939675a157702f0c1e3621b436a645af7f7244536ac20bfad628") {
            "Unexpected ONNX Runtime Android digest"
        }
    }
}
val verifyOcrRuntime by tasks.registering {
    inputs.files(ocrArtifact)
    doLast {
        val digest = MessageDigest.getInstance("SHA-256").digest(inputs.files.singleFile.readBytes())
        check(digest.joinToString("") { "%02x".format(it) } ==
            "bce5d6413a1a5ae3d7240033fbbc851ba3217d0a08d9769400e17a077f42cb2a") {
            "Unexpected Tesseract4Android runtime digest"
        }
    }
}
tasks.named("preBuild") { dependsOn(verifyOcrRuntime, verifyIndicRuntime) }
providers.gradleProperty("indicModels").orNull?.let { directory ->
    val verifyModels by tasks.registering {
        inputs.dir(directory)
        doLast {
            val expected = mapOf(
                "indic_conformer_hi.onnx" to "915c71e04dd7e5378a4057fdebb252b3a587188e4e99db6d7ce0909ad5ad05fa",
                "indic_conformer_mr.onnx" to "1ea81e55c4b9b12624c9d02a5b9c1b6f7c871c78a55ff52d333f81cb5136eaf2"
            )
            val files = inputs.files.files.associateBy { it.name }
            check(files.keys == expected.keys) { "Provide only the two IndicConformer files" }
            for ((name, file) in files) {
                val digest = MessageDigest.getInstance("SHA-256")
                file.inputStream().use { input ->
                    val block = ByteArray(1 shl 20)
                    while (true) {
                        val n = input.read(block)
                        if (n < 0) break
                        digest.update(block, 0, n)
                    }
                }
                check(digest.digest().joinToString("") { "%02x".format(it) } == expected[name]) {
                    "Unexpected language model: $name"
                }
            }
        }
    }
    tasks.named("preBuild") { dependsOn(verifyModels) }
}

dependencies {
    if (onPhoneTest) {
        add("guardImplementation", "com.github.MuntashirAkon:libadb-android:3.1.1")
        add("guardImplementation", "org.conscrypt:conscrypt-android:2.5.3")
        add("guardImplementation", "org.bouncycastle:bcprov-jdk15to18:1.81")
    }
    if (deviceCalls || onPhoneTest) {
        val calls = if (onPhoneTest) "guardImplementation" else "pilotImplementation"
        add(calls, "com.journeyapps:zxing-android-embedded:4.3.0")
        if (deviceCalls) add(calls, "com.squareup.okhttp3:okhttp:5.1.0")
        add(calls, "com.squareup.okhttp3:okhttp-tls:5.1.0") {
            exclude(group = "com.squareup.okhttp3", module = "okhttp-jvm")
        }
        add(calls, "androidx.core:core-telecom:1.1.0")
        add(calls, "io.github.webrtc-sdk:android:150.7871.10")
    }
    add("guardImplementation", "com.squareup.okhttp3:okhttp:5.1.0")
    ocrArtifact(libs.tesseract)
    indicRuntime(libs.onnxruntime)
    implementation(libs.onnxruntime)
    implementation(libs.zxing.core)
    implementation(libs.tesseract)
    // AndroidX Core & Lifecycle
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.appcompat)

    // Compose Core
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    // Compose Tooling
    implementation(libs.androidx.compose.ui.tooling.preview)
    if (!onPhoneTest) {
        debugImplementation(libs.androidx.compose.ui.tooling)
        debugImplementation(libs.androidx.compose.ui.test.manifest)
    }

    // Unit tests (offline scorer + OTP detector)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.compose.ui.test.junit)
    // Real org.json for JVM tests (android.jar only has stubs)
    testImplementation(libs.org.json)
}
