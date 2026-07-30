import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// google-services.json is not committed to the repository (it will be added in
// the Firebase setup chunk). Only apply the Google Services / Crashlytics
// plugins when the file is actually present, so the project keeps compiling
// for every contributor who hasn't set up a Firebase project yet.
val googleServicesJson = file("google-services.json")
val firebaseConfigured = googleServicesJson.exists()
if (firebaseConfigured) {
    apply(plugin = "com.google.gms.google-services")
    apply(plugin = "com.google.firebase.crashlytics")
}

// Local-only, uncommitted properties (see local.properties.example / SETUP.md).
// Never falls back to a real default — an empty string means "not configured".
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}
val revenueCatPublicSdkKey: String = localProperties.getProperty("REVENUECAT_PUBLIC_SDK_KEY", "")
// Google AI Studio key for direct-from-client Gemini calls (business
// discovery — see ExternalBusinessDiscoveryRepositoryImpl). Empty means "not
// configured": the repository treats that the same way the never-deployed
// Cloud Function treats a missing GEMINI_API_KEY secret (SERVICE_NOT_CONFIGURED),
// never a crash.
val geminiApiKey: String = localProperties.getProperty("GEMINI_API_KEY", "")
val debugStartDestinationOverride: String =
    localProperties.getProperty("DEBUG_START_DESTINATION", "main")

// Local, non-secret dev toggle for connecting to the Firebase Emulator Suite
// (see FIREBASE_SETUP.md). Read from local.properties so it never needs a
// code change to flip, but gated below by build type: release always forces
// this to false regardless of what's in local.properties (see buildTypes).
val useFirebaseEmulatorsRequested: Boolean =
    localProperties.getProperty("LOCALBUZZ_USE_FIREBASE_EMULATORS", "false").toBoolean()

android {
    namespace = "com.localbuzz.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.localbuzz.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0-chunk1"

        testInstrumentationRunner = "com.localbuzz.app.HiltTestRunner"

        buildConfigField("boolean", "FIREBASE_CONFIGURED", firebaseConfigured.toString())
        buildConfigField("String", "REVENUECAT_PUBLIC_SDK_KEY", "\"$revenueCatPublicSdkKey\"")
        buildConfigField("String", "GEMINI_API_KEY", "\"$geminiApiKey\"")
        buildConfigField(
            "String",
            "DEBUG_DEFAULT_START_DESTINATION",
            "\"$debugStartDestinationOverride\"",
        )
        // The local.properties request. IS_EMULATOR_MODE_AVAILABLE (below, per
        // build type) is the actual gate — release forces that to false no
        // matter what this value is, so emulator mode can never reach a
        // release build through this flag alone.
        buildConfigField(
            "boolean",
            "LOCALBUZZ_USE_FIREBASE_EMULATORS_REQUESTED",
            useFirebaseEmulatorsRequested.toString(),
        )
    }

    signingConfigs {
        getByName("debug") {
            // Uses the auto-generated Android debug keystore. Fine for local
            // development; release signing is configured in a later chunk.
        }
    }

    buildTypes {
        debug {
            isDebuggable = true
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            buildConfigField("boolean", "IS_DEBUG_MENU_ENABLED", "true")
            buildConfigField("boolean", "IS_EMULATOR_MODE_AVAILABLE", "true")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            buildConfigField("boolean", "IS_DEBUG_MENU_ENABLED", "false")
            buildConfigField("boolean", "IS_EMULATOR_MODE_AVAILABLE", "false")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    }
}

// Some transitive dependencies (observed: a Firebase artifact) pull in a
// newer kotlin-stdlib than this project's own Kotlin version, which the
// Kotlin compiler then refuses to read ("compiled with an incompatible
// version of Kotlin"). Force the stdlib family to the version matching
// libs.versions.toml's `kotlin` entry so the whole classpath agrees.
configurations.all {
    resolutionStrategy {
        force(
            "org.jetbrains.kotlin:kotlin-stdlib:${libs.versions.kotlin.get()}",
            "org.jetbrains.kotlin:kotlin-stdlib-jdk7:${libs.versions.kotlin.get()}",
            "org.jetbrains.kotlin:kotlin-stdlib-jdk8:${libs.versions.kotlin.get()}",
            "org.jetbrains.kotlin:kotlin-stdlib-common:${libs.versions.kotlin.get()}",
        )
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.work.runtime.ktx)

    implementation(platform(libs.compose.bom))
    androidTestImplementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.compose.foundation)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    // Hilt's own aggregating javac step (hiltJavaCompile*) reads Kotlin's
    // @Metadata annotations via this library. Dagger/Hilt 2.57+ no longer
    // shades it, so it must be added explicitly to track current Kotlin
    // metadata versions instead of whatever Hilt happened to bundle.
    annotationProcessor(libs.kotlin.metadata.jvm)
    testAnnotationProcessor(libs.kotlin.metadata.jvm)
    androidTestAnnotationProcessor(libs.kotlin.metadata.jvm)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    // Direct Gemini REST calls for business discovery (functions/ Cloud
    // Function equivalent isn't deployable on the Spark plan — see
    // ExternalBusinessDiscoveryRepositoryImpl).
    implementation(libs.okhttp)

    // Prepared for the location/maps chunk. No permissions are requested and
    // no location APIs are called from this chunk's code.
    implementation(libs.play.services.location)
    implementation(libs.play.services.maps)
    implementation(libs.maps.compose)

    // Prepared for the Firebase setup chunk. Safe to compile without
    // google-services.json because no Firebase API is called yet.
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.storage)
    implementation(libs.firebase.functions)
    implementation(libs.firebase.messaging)
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.config)
    implementation(libs.firebase.appcheck)
    implementation(libs.firebase.appcheck.playintegrity)
    debugImplementation(libs.firebase.appcheck.debug)

    // Prepared for the subscriptions chunk. No key is configured yet — see
    // core/billing/NoOpSubscriptionManager.
    implementation(libs.revenuecat.purchases)
    implementation(libs.revenuecat.purchases.ui)

    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)

    implementation(libs.androidx.datastore.preferences)

    testImplementation(libs.junit)
    testImplementation(libs.truth)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.hilt.android.testing)
    testImplementation(libs.mockito.kotlin)
    kspTest(libs.hilt.compiler)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.hilt.android.testing)
    kspAndroidTest(libs.hilt.compiler)
}
