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

// Reproducible release signing. Keep credentials in the ignored
// keystore.properties file or provide the VESPER_* environment variables.
val keystoreProps: Properties = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun String.withoutOptionalQuotes(): String {
    val value = trim()
    return when {
        value.length >= 2 && value.first() == '"' && value.last() == '"' -> value.substring(1, value.length - 1)
        value.length >= 2 && value.first() == '\'' && value.last() == '\'' -> value.substring(1, value.length - 1)
        else -> value
    }
}

fun signingValue(propertyName: String, environmentName: String): String =
    keystoreProps.getProperty(propertyName).orEmpty()
        .ifBlank { System.getenv(environmentName) ?: "" }
        .withoutOptionalQuotes()

// Read the path directly so a normal Windows path such as C:\Users\... keeps
// its backslashes; java.util.Properties treats backslashes as escape markers.
val configuredStorePath = rootProject.file("keystore.properties")
    .takeIf { it.isFile }
    ?.useLines { lines ->
        lines.map(String::trim)
            .firstOrNull { it.isNotEmpty() && !it.startsWith("#") && it.substringBefore('=').trim() == "storeFile" }
            ?.substringAfter('=', "")
    }
    .orEmpty()

val releaseStorePath = configuredStorePath
    .ifBlank { System.getenv("VESPER_KEYSTORE_PATH") ?: "" }
    .withoutOptionalQuotes()
val releaseStorePassword = signingValue("storePassword", "VESPER_KEYSTORE_PASSWORD")
val releaseKeyAlias = signingValue("keyAlias", "VESPER_KEY_ALIAS")
val releaseKeyPassword = signingValue("keyPassword", "VESPER_KEY_PASSWORD")
val releaseStoreFile = releaseStorePath.takeIf { it.isNotBlank() }?.let(rootProject::file)
val releaseSigningConfigured =
    releaseStoreFile?.isFile == true &&
        releaseStorePassword.isNotBlank() &&
        releaseKeyAlias.isNotBlank() &&
        releaseKeyPassword.isNotBlank()

// One consumer key for the whole Nova app (not per end user).
// Must live in the REAL project-root local.properties (the file Android
// Studio already created with sdk.dir). local.properties.example is ignored.
val localPropertiesFile = rootProject.file("local.properties")
val openSubtitlesApiKey: String =
    localProps.getProperty("openSubtitlesApiKey").orEmpty()
        .ifBlank { System.getenv("OPENSUBTITLES_API_KEY") ?: "" }
        .trim()

// RevenueCat's Google public SDK key is intentionally supplied outside source.
// It is embedded in the APK by design, but keeping environments out of Git
// prevents accidental production/test project mix-ups. Monetization enforcement
// stays off unless explicitly enabled as a separate setting.
val revenueCatGoogleApiKey: String =
    localProps.getProperty("revenueCatGoogleApiKey").orEmpty()
        .ifBlank { System.getenv("REVENUECAT_GOOGLE_API_KEY") ?: "" }
        .trim()
val monetizationEnforcementEnabled: Boolean =
    localProps.getProperty("monetizationEnforcementEnabled").orEmpty()
        .ifBlank { System.getenv("VESPER_MONETIZATION_ENFORCEMENT") ?: "false" }
        .trim()
        .equals("true", ignoreCase = true)
check(!monetizationEnforcementEnabled || revenueCatGoogleApiKey.isNotBlank()) {
    "Monetization enforcement requires revenueCatGoogleApiKey (or REVENUECAT_GOOGLE_API_KEY)"
}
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
    compileSdk = 36

    defaultConfig {
        // Permanent Google Play identity. Keep the Kotlin namespace above
        // unchanged; source packages are an internal implementation detail.
        applicationId = "studio.vesper.player"
        minSdk = 26
        targetSdk = 36
        versionCode = 13
        versionName = "1.1.3"

        testInstrumentationRunner = "com.nova.iptv.NovaTestRunner"
        vectorDrawables.useSupportLibrary = true

        buildConfigField("String", "TMDB_API_KEY", "\"$tmdbApiKey\"")
        buildConfigField("String", "OPENSUBTITLES_API_KEY", "\"$openSubtitlesApiKey\"")
        buildConfigField("String", "REVENUECAT_GOOGLE_API_KEY", "\"$revenueCatGoogleApiKey\"")
        buildConfigField("boolean", "MONETIZATION_ENFORCEMENT_ENABLED", monetizationEnforcementEnabled.toString())
        buildConfigField("String", "PREMIUM_ENTITLEMENT_ID", "\"premium\"")
        
        resValue("string", "search_authority", "studio.vesper.player.search")
        resValue("string", "search_intent_data", "content://studio.vesper.player.search/play")
    }

    flavorDimensions += "formFactor"
    productFlavors {
        create("phone") {
            dimension = "formFactor"
        }
        create("tv") {
            dimension = "formFactor"
        }
    }

    signingConfigs {
        if (releaseSigningConfigured) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
                enableV4Signing = true
            }
        } else {
            logger.warn(
                "Release signing is not configured. Copy keystore.properties.example to " +
                    "keystore.properties and fill it locally; release APKs will otherwise be unsigned.",
            )
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            resValue("string", "search_authority", "studio.vesper.player.debug.search")
            resValue("string", "search_intent_data", "content://studio.vesper.player.debug.search/play")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (releaseSigningConfigured) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        create("smoke") {
            // Release-equivalent R8/resource shrinking with an isolated package
            // and debug signature for safe physical-device playback checks.
            initWith(getByName("release"))
            applicationIdSuffix = ".smoke"
            versionNameSuffix = "-smoke"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            resValue("string", "search_authority", "studio.vesper.player.smoke.search")
            resValue("string", "search_intent_data", "content://studio.vesper.player.smoke.search/play")
        }
        create("benchmark") {
            initWith(getByName("release"))
            applicationIdSuffix = ".benchmark"
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
            isShrinkResources = false
            matchingFallbacks += listOf("release")
            resValue("string", "search_authority", "studio.vesper.player.benchmark.search")
            resValue("string", "search_intent_data", "content://studio.vesper.player.benchmark.search/play")
        }
    }

    sourceSets {
        getByName("benchmark").java.srcDir("src/baselineFixtures/java")
        maybeCreate("benchmarkRelease").apply {
            java.srcDir("src/baselineFixtures/java")
        }
        maybeCreate("nonMinifiedRelease").apply {
            java.srcDir("src/baselineFixtures/java")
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

    sourceSets.getByName("androidTest").assets.srcDir(file("schemas"))
}

composeCompiler {
    reportsDestination = layout.buildDirectory.dir("compose_compiler")
    metricsDestination = layout.buildDirectory.dir("compose_compiler")
    stabilityConfigurationFile = layout.projectDirectory.file("compose_stability.conf")
}

androidComponents {
    onVariants { variant ->
        if (variant.buildType == "benchmarkRelease" || variant.buildType == "nonMinifiedRelease") {
            variant.sources.manifests.addStaticManifestFile(
                "src/nonMinifiedRelease/AndroidManifest.xml",
            )
        }
    }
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
    implementation(project(":core-import"))
    implementation(project(":core-domain"))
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
    implementation(libs.compose.material3)
    implementation(libs.compose.runtime)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    implementation(libs.tv.material)
    implementation(libs.tv.provider)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.ui)
    implementation(libs.media3.datasource.okhttp)
    // Casting: the sender SDK with the Default Media Receiver, which needs no Cast Developer Console
    // registration. The receiver fetches the URL itself; player state stays with the local ExoPlayer.
    implementation(libs.play.services.cast.framework)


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
    implementation(libs.datastore.core.okio)

    implementation(libs.retrofit)
    implementation(libs.retrofit.moshi)
    implementation(libs.okhttp)
    implementation(libs.moshi)
    implementation(libs.moshi.kotlin)
    ksp(libs.moshi.codegen)
    implementation(libs.okio)

    implementation(libs.coil.compose)
    implementation(libs.work.runtime)
    implementation(libs.startup.runtime)
    implementation(libs.timber)
    // Legacy reader only (data/local/vault/LegacyVault.kt): imports the v1.0.x EncryptedSharedPreferences
    // vault into the AndroidKeyStore-backed DataStore vault. Remove in v1.2.0.
    implementation(libs.security.crypto)
    implementation(libs.profileinstaller)
    implementation(libs.coroutines.android)
    implementation(libs.documentfile)
    implementation(libs.zxing.core)
    // RevenueCat owns its transitive BillingClient. Do not also add a direct
    // com.android.billingclient dependency or force a conflicting version.
    implementation(libs.revenuecat.purchases)

    baselineProfile(project(":baselineprofile"))

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.paging.testing)
    testImplementation(libs.okio)
    testImplementation("org.xerial:sqlite-jdbc:3.41.2.2")

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.hilt.testing)
    androidTestImplementation(libs.room.testing)
    kspAndroidTest(libs.hilt.compiler)
}

tasks.register("testDebugUnitTest") {
    dependsOn("testPhoneDebugUnitTest", "testTvDebugUnitTest")
}

tasks.register("lintDebug") {
    dependsOn("lintPhoneDebug", "lintTvDebug")
}
