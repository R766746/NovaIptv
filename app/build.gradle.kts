import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.baselineprofile)
}

// TMDB key: local.properties tmdbApiKey=  then TMDB_API_KEY env.
// Blank disables TMDB artwork (iTunes / Wikipedia / TVMaze can still run).
// Never bake a fallback key into the AAB.
// Note: `java.util.Properties` cannot be referenced by dotted name in a .kts
// script (`java` binds to script scope), hence the top-level import.
val localProps: Properties = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

val tmdbApiKey: String = run {
    localProps.getProperty("tmdbApiKey").orEmpty()
        .ifBlank { System.getenv("TMDB_API_KEY") ?: "" }
        .trim()
}

// One consumer key for the whole Nova app (not per end user).
// Must live in the REAL project-root local.properties (the file Android
// Studio already created with sdk.dir). local.properties.example is ignored.
val localPropertiesFile = rootProject.file("local.properties")
val openSubtitlesApiKey: String =
    localProps.getProperty("openSubtitlesApiKey").orEmpty()
        .ifBlank { System.getenv("OPENSUBTITLES_API_KEY") ?: "" }
        .trim()
if (openSubtitlesApiKey.isBlank()) {
    logger.warn(
        "OpenSubtitles: no openSubtitlesApiKey in ${localPropertiesFile.absolutePath}. " +
            "Add that line (not in local.properties.example) then Clean/Rebuild.",
    )
} else {
    logger.lifecycle("OpenSubtitles: consumer key configured (${openSubtitlesApiKey.length} chars)")
}
if (tmdbApiKey.isBlank()) {
    logger.warn(
        "TMDB: no tmdbApiKey in ${localPropertiesFile.absolutePath}. " +
            "Artwork from TMDB is disabled until you add tmdbApiKey= then Clean/Rebuild. " +
            "Do not put a key in source.",
    )
} else {
    logger.lifecycle("TMDB: API key configured (${tmdbApiKey.length} chars)")
}

android {
    namespace = "com.nova.iptv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nova.iptv"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "com.nova.iptv.NovaTestRunner"
        vectorDrawables.useSupportLibrary = true

        buildConfigField("int", "QA_CHANNEL_COUNT", "0")
        buildConfigField("String", "TMDB_API_KEY", "\"$tmdbApiKey\"")
        buildConfigField("String", "OPENSUBTITLES_API_KEY", "\"$openSubtitlesApiKey\"")
    }

    // Release signing: loads keystore.properties (storeFile, storePassword, keyAlias, keyPassword)
    // or env vars KEYSTORE_FILE / KEYSTORE_PASSWORD / KEY_ALIAS / KEY_PASSWORD,
    // or fallback files release.keystore. If not found, CI falls back to debug keystore.
    signingConfigs {
        create("release") {
            val propsFile = rootProject.file("keystore.properties")
            val ksProps = Properties().apply {
                if (propsFile.exists()) propsFile.inputStream().use { load(it) }
            }
            val envStorePath = System.getenv("KEYSTORE_FILE")
                ?: System.getenv("KEYSTORE_PATH")
                ?: ksProps.getProperty("storeFile")
                ?: ""
            val explicitFile = if (envStorePath.isNotBlank()) file(envStorePath) else null

            val fallbackCandidates = listOf(
                explicitFile,
                rootProject.file("release.keystore"),
                file("release.keystore"),
                rootProject.file("app/release.keystore"),
            ).filterNotNull()

            val finalStore = fallbackCandidates.firstOrNull { it.exists() }

            if (finalStore != null && finalStore.exists()) {
                storeFile = finalStore
                storePassword = ksProps.getProperty("storePassword")
                    ?: System.getenv("KEYSTORE_PASSWORD") ?: ""
                keyAlias = ksProps.getProperty("keyAlias")
                    ?: System.getenv("KEY_ALIAS") ?: ""
                keyPassword = ksProps.getProperty("keyPassword")
                    ?: System.getenv("KEY_PASSWORD") ?: ""
                logger.lifecycle("Release signing: using keystore ${finalStore.absolutePath} alias=${keyAlias}")
            } else {
                logger.warn("Release keystore not found at keystore.properties / release.keystore — CI will fall back to debug keystore. For production, add KEYSTORE_BASE64 secret.")
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // Use release keystore if present, otherwise debug for CI installability
            val releaseSigning = signingConfigs.findByName("release")
            signingConfig = if (releaseSigning != null && releaseSigning.storeFile != null && releaseSigning.storeFile!!.exists()) {
                releaseSigning
            } else {
                signingConfigs.getByName("debug")
            }
        }
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
            matchingFallbacks += listOf("release")
            buildConfigField("int", "QA_CHANNEL_COUNT", "10000")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-opt-in=androidx.tv.material3.ExperimentalTvMaterial3Api",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
            "-opt-in=androidx.compose.ui.ExperimentalComposeUiApi",
            "-opt-in=androidx.media3.common.util.UnstableApi",
            "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi",
        )
    }

    buildFeatures {
        compose = true
        viewBinding = false
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/LICENSE.md"
            excludes += "META-INF/LICENSE-notice.md"
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = false
        animationsDisabled = true
    }
}

composeCompiler {
    reportsDestination = layout.buildDirectory.dir("compose_compiler")
    metricsDestination = layout.buildDirectory.dir("compose_compiler")
}

ksp {
    arg("room.schemaLocation", file("schemas").path)
    arg("room.generateKotlin", "true")
}

// Changing local.properties must rebuild BuildConfig or the key stays empty.
afterEvaluate {
    tasks.matching { it.name.contains("BuildConfig", ignoreCase = true) }.configureEach {
        if (localPropertiesFile.exists()) inputs.file(localPropertiesFile)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.runtime)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    implementation(libs.tv.material)
    implementation(libs.tv.foundation)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.ui)
    implementation(libs.media3.ui.leanback)
    implementation(libs.media3.session)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.media3.transformer)
    implementation(libs.androidx.media)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.hilt.work)
    ksp(libs.hilt.ext.compiler)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    implementation(libs.room.paging)
    ksp(libs.room.compiler)
    implementation(libs.paging.runtime)
    implementation(libs.paging.compose)

    implementation(libs.navigation.compose)
    implementation(libs.datastore.preferences)

    implementation(libs.retrofit)
    implementation(libs.retrofit.moshi)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.moshi)
    implementation(libs.moshi.kotlin)
    ksp(libs.moshi.codegen)
    implementation(libs.okio)

    implementation(libs.coil.compose)
    implementation(libs.work.runtime)
    implementation(libs.startup.runtime)
    implementation(libs.timber)
    implementation(libs.security.crypto)
    implementation(libs.profileinstaller)
    implementation(libs.coroutines.android)
    implementation(libs.documentfile)

    baselineProfile(project(":baselineprofile"))

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.okio)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.hilt.testing)
    kspAndroidTest(libs.hilt.compiler)
}
