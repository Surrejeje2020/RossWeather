import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// Firma di release: da keystore.properties (locale, fuori da git) o da variabili d'ambiente (GitHub Actions).
// La chiave deve restare la stessa per sempre, altrimenti Android rifiuta l'aggiornamento.
val keystoreProps = rootProject.file("keystore.properties").takeIf { it.exists() }
    ?.let { f -> Properties().apply { f.inputStream().use { load(it) } } }
fun signing(key: String, env: String): String? = keystoreProps?.getProperty(key) ?: System.getenv(env)?.takeIf { it.isNotBlank() }
val releaseStoreFile = signing("storeFile", "ROSSWEATHER_KEYSTORE")

android {
    namespace = "com.rossweather"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.rossweather"
        minSdk = 26
        targetSdk = 37
        // versionCode deve crescere sempre: serve all'aggiornamento dall'app.
        versionCode = 12
        versionName = "0.11.0"
        // Dove l'app cerca le nuove versioni (repository pubblico: nessun token).
        buildConfigField("String", "UPDATE_URL", "\"https://github.com/surrejeje2020/rossweather/releases/latest/download/latest.json\"")
    }

    signingConfigs {
        create("release") {
            if (releaseStoreFile != null) {
                storeFile = file(releaseStoreFile)
                storePassword = signing("storePassword", "ROSSWEATHER_KEYSTORE_PASSWORD")
                keyAlias = signing("keyAlias", "ROSSWEATHER_KEY_ALIAS") ?: "rossweather"
                keyPassword = signing("keyPassword", "ROSSWEATHER_KEY_PASSWORD") ?: storePassword
            }
        }
    }

    buildTypes {
        debug {
            // Identificativo separato: l'APK di prova convive con le versioni firmate di release.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            // L'APK di prova non si aggiorna dall'app: latest.json descrive la versione firmata.
            buildConfigField("boolean", "UPDATES_ENABLED", "false")
        }
        release {
            isMinifyEnabled = false
            buildConfigField("boolean", "UPDATES_ENABLED", "true")
            if (releaseStoreFile != null) signingConfig = signingConfigs.getByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions {
        // Gli stub di android.jar restituiscono valori di default: basta per i test del contenuto dei widget.
        unitTests.isReturnDefaultValues = true
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.maplibre.android)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.androidx.glance.appwidget.testing)
}
