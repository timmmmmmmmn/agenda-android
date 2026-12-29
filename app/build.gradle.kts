import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Ondertekening: op GitHub uit de geheime instellingen, lokaal uit
// ../agenda-release.properties (staat buiten de repo).
val localSigning = Properties().apply {
    val file = rootProject.file("../agenda-release.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
fun signing(name: String): String? = System.getenv(name) ?: localSigning.getProperty(name)

// Elke build op GitHub krijgt een hoger versienummer, zodat Android hem als update ziet.
val buildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

android {
    namespace = "nl.timvanbergen.agenda"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "nl.timvanbergen.agenda"
        minSdk = 26
        targetSdk = 37
        versionCode = buildNumber
        versionName = "1.0.$buildNumber"
        buildConfigField("String", "SERVER", "\"https://agenda.timvanbergen.nl\"")
    }

    signingConfigs {
        create("release") {
            signing("AGENDA_KEYSTORE")?.let { storeFile = file(it) }
            storePassword = signing("AGENDA_KEYSTORE_PASSWORD")
            keyAlias = signing("AGENDA_KEY_ALIAS")
            keyPassword = signing("AGENDA_KEY_PASSWORD")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    buildTypes {
        // Om tegen een eigen server te testen: ./gradlew assembleDebug -Pserver=http://localhost:8788
        debug {
            providers.gradleProperty("server").orNull?.let { buildConfigField("String", "SERVER", "\"$it\"") }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.customview)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.kotlinx.coroutines.android)
}
