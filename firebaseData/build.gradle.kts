import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Firebase adapters (ADR-0021). The only module allowed to depend on the GitLive Firebase SDK.
// It implements the repository and platform contracts declared in :shared; nothing in :shared imports it.
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.kotlinSerialization) // @Serializable DTOs for GitLive documents
}

kotlin {
    iosArm64()
    iosSimulatorArm64()

    android {
        namespace = "com.ahmetbozkan.fartmap.firebase"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()

        compilerOptions {
            jvmTarget = JvmTarget.JVM_17
        }
        // Pure DTO/mapper tests (no Firebase init): `./gradlew :firebaseData:testAndroidHostTest`.
        withHostTest {}
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":shared"))
            implementation(libs.koin.core)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime) // LocalDate in the shared stats model
            // implementation, not api: GitLive types must not leak into androidApp/umbrella (ADR-0021).
            implementation(libs.gitlive.firebase.auth)
            implementation(libs.gitlive.firebase.firestore)
            implementation(libs.gitlive.firebase.storage)
            implementation(libs.gitlive.firebase.functions)
            implementation(libs.gitlive.firebase.analytics)
            implementation(libs.gitlive.firebase.crashlytics)
            implementation(libs.gitlive.firebase.messaging)
            implementation(libs.gitlive.firebase.config)
        }
        androidMain.dependencies {
            implementation(project.dependencies.platform(libs.android.firebase.bom))
            // FartMapMessagingService and the auto-init flag use the native API directly (STORY-01-08-06).
            implementation(libs.android.firebase.messaging)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.serialization.json) // decodes DTOs from JSON in tests
            implementation(libs.kotlinx.coroutines.test) // virtual time for listener retry tests
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.kotlin.testJunit)
        }
    }
}
