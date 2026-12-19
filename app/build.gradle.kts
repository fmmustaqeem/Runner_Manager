plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val configuredGitHubClientId = providers.gradleProperty("githubAppClientId")
    .orElse(providers.environmentVariable("FM_GITHUB_APP_CLIENT_ID"))
    .getOrElse("")
val configuredRuntimePublicKey = providers.gradleProperty("fmRuntimeSigningPublicKey")
    .orElse(providers.environmentVariable("FM_RUNTIME_SIGNING_PUBLIC_KEY"))
    .getOrElse("")
val runtimeManifestUrl = providers.gradleProperty("fmRuntimeManifestUrl").orElse(providers.environmentVariable("FM_RUNTIME_MANIFEST_URL")).getOrElse("")
val runtimeSignatureUrl = providers.gradleProperty("fmRuntimeSignatureUrl").orElse(providers.environmentVariable("FM_RUNTIME_SIGNATURE_URL")).getOrElse("")
val runtimeArchiveUrl = providers.gradleProperty("fmRuntimeArchiveUrl").orElse(providers.environmentVariable("FM_RUNTIME_ARCHIVE_URL")).getOrElse("")

// Release credentials are supplied only by the build environment. Never commit a keystore.
val releaseStorePath = providers.environmentVariable("FM_RELEASE_STORE_FILE").orNull
val releaseStorePassword = providers.environmentVariable("FM_RELEASE_STORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("FM_RELEASE_KEY_ALIAS").orNull
val releaseKeyPassword = providers.environmentVariable("FM_RELEASE_KEY_PASSWORD").orNull
val releaseSigningConfigured =
    !releaseStorePath.isNullOrBlank() &&
    !releaseStorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank() &&
    (releaseStorePath?.let { file(it).isFile } == true)

val appVersionCode = providers.gradleProperty("appVersionCode")
    .orElse(providers.environmentVariable("APP_VERSION_CODE"))
    .map { it.toInt() }
    .getOrElse(1)
require(appVersionCode > 0) { "appVersionCode must be a positive integer." }

val appVersionName = providers.gradleProperty("appVersionName")
    .orElse(providers.environmentVariable("APP_VERSION_NAME"))
    .getOrElse("0.1.0")

android {
    buildFeatures { buildConfig = true }
    namespace = "com.fm.runnermanager"
    compileSdk = 35

    defaultConfig {
        // This applicationId is the permanent Android upgrade identity. Do not change it.
        applicationId = "com.fm.runnermanager"
        minSdk = 26
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName
        val escapedClientId = configuredGitHubClientId.replace("\\", "\\\\").replace("\"", "\\\"")
        buildConfigField("String", "GITHUB_APP_CLIENT_ID", "\"$escapedClientId\"")
        val escapedRuntimePublicKey = configuredRuntimePublicKey
            .replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
        buildConfigField("String", "FM_RUNTIME_SIGNING_PUBLIC_KEY", "\"$escapedRuntimePublicKey\"")
        fun escapeBuildConfig(value: String) = value.replace("\\", "\\\\").replace("\"", "\\\"")
        buildConfigField("String", "FM_RUNTIME_MANIFEST_URL", "\"${escapeBuildConfig(runtimeManifestUrl)}\"")
        buildConfigField("String", "FM_RUNTIME_SIGNATURE_URL", "\"${escapeBuildConfig(runtimeSignatureUrl)}\"")
        buildConfigField("String", "FM_RUNTIME_ARCHIVE_URL", "\"${escapeBuildConfig(runtimeArchiveUrl)}\"")
    }

    signingConfigs {
        create("release") {
            if (releaseSigningConfigured) {
                storeFile = file(releaseStorePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (releaseSigningConfigured) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    // PRoot is an executable ELF payload stored in jniLibs and must be extracted
    // to nativeLibraryDir so Android can exec it on modern releases.
    packaging { jniLibs { useLegacyPackaging = true } }
}

// Do not silently produce an unsigned "release" APK that cannot update an installed signed app.
gradle.taskGraph.whenReady {
    val requestsReleaseArtifact = allTasks.any {
        it.name in setOf("assembleRelease", "bundleRelease", "packageRelease")
    }
    if (requestsReleaseArtifact && !releaseSigningConfigured) {
        throw GradleException(
            "Release signing is not configured. Supply FM_RELEASE_STORE_FILE, " +
                "FM_RELEASE_STORE_PASSWORD, FM_RELEASE_KEY_ALIAS and FM_RELEASE_KEY_PASSWORD. " +
                "Never commit the keystore or passwords."
        )
    }
}

dependencies {
    implementation("org.apache.commons:commons-compress:1.28.0")
    testImplementation("junit:junit:4.13.2")
}
