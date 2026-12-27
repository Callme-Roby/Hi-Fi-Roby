import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

// La clé de signature vient des secrets GitHub, jamais du dépôt.
val keystorePath: String? = System.getenv("SOCLE_KEYSTORE_FILE")
val keystorePassword: String? = System.getenv("SOCLE_KEYSTORE_PASSWORD")
val build: Int = System.getenv("SOCLE_BUILD_NUMBER")?.toIntOrNull() ?: 1

// Facultatif, pour une compilation sur ordinateur : spotify.clientId=… dans local.properties, ignoré par Git.
// L'APK mis en ligne n'en contient pas : on le saisit dans Socle.
val spotifyClientId: String = rootProject.file("local.properties").takeIf { it.exists() }
    ?.inputStream()?.use { Properties().apply { load(it) }.getProperty("spotify.clientId") }.orEmpty().trim()

android {
    namespace = "app.socle"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.socle"
        minSdk = 28
        targetSdk = 36
        versionCode = build
        versionName = "1.0.$build"
        buildConfigField("String", "SPOTIFY_CLIENT_ID", "\"$spotifyClientId\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystorePath != null && keystorePassword != null) {
            create("socle") {
                storeFile = file(keystorePath)
                storePassword = keystorePassword
                keyAlias = "socle"
                keyPassword = keystorePassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Sans clé fournie : clé temporaire de la machine, signalée dans le nom de l'APK.
            signingConfig = signingConfigs.findByName("socle") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    androidResources {
        localeFilters += "fr"
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
                it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
                it.maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1)
            }
        }
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.coroutines.android)
    implementation(libs.serialization.json)
    // Kit officiel de Spotify, absent des dépôts Maven. Il lit ses messages avec Gson.
    implementation(files("libs/spotify/spotify-app-remote-release-0.8.0.aar"))
    implementation(libs.gson)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.test.core)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.test.ext)
    androidTestImplementation(libs.test.uiautomator)
}
