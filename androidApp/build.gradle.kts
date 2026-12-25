import com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.googleServices)
    // Injects the Crashlytics build id; without it the Crashlytics SDK pulled in by :firebaseData aborts app start.
    alias(libs.plugins.firebaseCrashlytics)
}

// Untracked secrets (androidApp/secrets.properties, written by scripts/inject-config.sh). Missing values stay empty
// so the build never fails on a missing secret; the feature that needs the key fails loudly at runtime instead.
val secrets = Properties().apply {
    val file = rootProject.file("androidApp/secrets.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun secret(name: String): String = secrets.getProperty(name, "")

/** A flavor's public RevenueCat SDK key, or empty. The secret `sk_` key must never end up in an app. */
fun revenueCatSdkKey(name: String): String = envOrSecret(name).also {
    require(it.isEmpty() || it.startsWith("goog_")) { "$name must be the public goog_ SDK key, never an sk_ key" }
}

/** An environment variable (CI) first, then the untracked file. */
fun envOrSecret(name: String): String = System.getenv(name)?.takeIf { it.isNotBlank() } ?: secret(name)

// Release signing: the upload keystore, from CI env vars or untracked secrets.properties (never tracked). Without it
// release builds come out unsigned, which is enough for CI to check R8; Play only accepts the signed bundle.
val releaseStoreFile = envOrSecret("RELEASE_STORE_FILE")
val hasReleaseSigning = listOf("RELEASE_STORE_FILE", "RELEASE_STORE_PASSWORD", "RELEASE_KEY_ALIAS", "RELEASE_KEY_PASSWORD")
    .all { envOrSecret(it).isNotBlank() }

// Local smoke tests of a minified build only (-Pfartmap.signReleaseWithDebug=true). Play rejects debug-signed uploads.
val signReleaseWithDebug = providers.gradleProperty("fartmap.signReleaseWithDebug").orNull == "true"

// Google's public sample AdMob app id.
val admobTestAppId = "ca-app-pub-3940256099942544~3347511713"

// CI passes these from the release workflow; local builds keep 1 / 1.0 (Play needs a higher code on each upload).
val appVersionCode = providers.gradleProperty("fartmap.versionCode").orNull?.toInt() ?: 1
val appVersionName = providers.gradleProperty("fartmap.versionName").orNull ?: "1.0"

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(project(":firebaseData"))
    implementation(libs.koin.android)

    implementation(libs.androidx.activity.compose)

    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)
}

android {
    namespace = "com.ahmetbozkan.fartmap"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.ahmetbozkan.fartmap"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = appVersionCode
        versionName = appVersionName
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile)
                storePassword = envOrSecret("RELEASE_STORE_PASSWORD")
                keyAlias = envOrSecret("RELEASE_KEY_ALIAS")
                keyPassword = envOrSecret("RELEASE_KEY_PASSWORD")
            }
        }
    }

    // One dimension: which backend the build talks to (planning/architecture/Backend.md §8).
    flavorDimensions += "env"
    productFlavors {
        create("dev") {
            dimension = "env"
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            resValue("string", "app_name", "Fart Map Dev")
            buildConfigField("String", "APP_ENV", "\"dev\"")
            // Read by the Maps SDK from the manifest (com.google.android.geo.API_KEY); empty → blank tiles, no crash.
            manifestPlaceholders["mapsApiKey"] = secret("MAPS_API_KEY_DEV")
            // Public RevenueCat SDK key of this flavor's Play app; empty → the store reports itself unavailable.
            buildConfigField("String", "REVENUECAT_API_KEY", "\"${revenueCatSdkKey("REVENUECAT_SDK_KEY_DEV")}\"")
            // Google's public test app and test ad unit: always a test ad, never revenue (ADR-0017).
            manifestPlaceholders["admobAppId"] = admobTestAppId
            buildConfigField("String", "ADMOB_REWARDED_UNIT", "\"ca-app-pub-3940256099942544/5224354917\"")
        }
        create("prod") {
            dimension = "env"
            resValue("string", "app_name", "Fart Map")
            buildConfigField("String", "APP_ENV", "\"prod\"")
            manifestPlaceholders["mapsApiKey"] = secret("MAPS_API_KEY_PROD")
            // Stays empty until onAccountDeletionRevenueCat runs in prod (monetization-plumbing chunk 7): the SDK
            // registers every user at RevenueCat, and a deleted account must be deletable there from day one.
            buildConfigField("String", "REVENUECAT_API_KEY", "\"${revenueCatSdkKey("REVENUECAT_SDK_KEY_PROD")}\"")
            // No ads until the owner's AdMob ids exist (not secret, they go here): an empty ad unit switches ads off.
            // The SDK crashes at app start without an app id, so the test one stands in until then.
            manifestPlaceholders["admobAppId"] = admobTestAppId
            buildConfigField("String", "ADMOB_REWARDED_UNIT", "\"\"")
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        release {
            // R8 shrinks and obfuscates; the Crashlytics plugin uploads the mapping file so stack traces stay readable.
            isMinifyEnabled = true
            isShrinkResources = true
            // PR CI builds the minified app only to catch R8 problems; it passes false so no mapping is uploaded.
            configure<CrashlyticsExtension> {
                mappingFileUploadEnabled =
                    providers.gradleProperty("fartmap.uploadCrashlyticsMapping").orNull != "false"
            }
            signingConfig = when {
                hasReleaseSigning -> signingConfigs.getByName("release")
                signReleaseWithDebug -> signingConfigs.getByName("debug")
                else -> null
            }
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
        buildConfig = true
        // AGP 9 disables resValue by default; the flavors above define app_name with it.
        resValues = true
    }
}

// No live build without the legal pages. PR CI builds the unsigned prod release only to catch R8 problems and says so.
if (providers.gradleProperty("fartmap.allowMissingLegalPages").orNull != "true") {
    tasks.matching { it.name == "preProdReleaseBuild" }.configureEach { dependsOn(":shared:checkLegalPages") }
}
