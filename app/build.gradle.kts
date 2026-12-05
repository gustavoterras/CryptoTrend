plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.jetbrains.kotlin.android)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.dagger.hilt)
    alias(libs.plugins.serialization)
    alias(libs.plugins.kover)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.appdistribution)
}

android {
    namespace = "br.com.terras.app.cryptotrend"
    compileSdk = 34

    defaultConfig {
        applicationId = "br.com.terras.app.cryptotrend"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        val ciAppCheckDebugToken = (System.getenv("FIREBASE_APPCHECK_DEBUG_TOKEN") ?: "")
            .trim()
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")

        release {
            isMinifyEnabled = false
            buildConfigField("String", "CI_APP_CHECK_DEBUG_TOKEN", "\"\"")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            signingConfig = signingConfigs.getByName("debugConfig")
            buildConfigField("String", "CI_APP_CHECK_DEBUG_TOKEN", "\"$ciAppCheckDebugToken\"")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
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

    firebaseAppDistribution {
        appId = "1:942204810323:android:ef2eb8ae55a51e16fdc2a6"
        artifactType = findProperty("artifactType")?.toString()
            ?: System.getenv("FIREBASE_ARTIFACT_TYPE")
            ?: "APK"
        val customReleaseNotes = findProperty("releaseNotes")?.toString()
            ?: System.getenv("FIREBASE_RELEASE_NOTES")
        if (!customReleaseNotes.isNullOrBlank()) {
            releaseNotes = customReleaseNotes
        }
        val customGroups = findProperty("groups")?.toString()
            ?: System.getenv("FIREBASE_TESTER_GROUPS")
        if (!customGroups.isNullOrBlank()) {
            groups = customGroups
        }
        val customTesters = findProperty("testers")?.toString()
            ?: System.getenv("FIREBASE_TESTERS")
        if (!customTesters.isNullOrBlank()) {
            testers = customTesters
        }
        val credentialsFile = findProperty("serviceCredentialsFile")?.toString()
            ?: System.getenv("GOOGLE_APPLICATION_CREDENTIALS")
        if (!credentialsFile.isNullOrBlank()) {
            serviceCredentialsFile = credentialsFile
        }
    }
}

dependencies {
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.ai)
    // implementation(libs.firebase.firestore)
    // implementation(libs.firebase.auth)
    implementation(libs.firebase.appcheck.recaptcha)
    implementation(libs.firebase.appcheck.debug)
    // implementation(libs.androidx.credentials)
    // implementation(libs.androidx.credentials.play.services)
    // implementation(libs.googleid)
    implementation(project(":core:dsm"))
    implementation(project(":core:common"))
    implementation(project(":core:navigation"))
    implementation(project(":core:network"))
    implementation(project(":core:database"))
    implementation(project(":data:coingecko"))
    implementation(project(":data:coinbase"))
    implementation(project(":data:kraken"))
    implementation(project(":data:newsapi"))
    implementation(project(":data:alternative"))
    implementation(project(":feature:favorites"))
    implementation(project(":feature:feeds"))
    implementation(project(":feature:coins"))
    implementation(project(":feature:search"))
    implementation(project(":feature:portfolio"))

    kover(project(":core:common"))
    kover(project(":core:database"))
    kover(project(":data:coingecko"))
    kover(project(":data:coinbase"))
    kover(project(":data:kraken"))
    kover(project(":data:newsapi"))
    kover(project(":data:alternative"))
    "kover"(project(":feature:favorites"))
    kover(project(":feature:feeds"))
    kover(project(":feature:coins"))
    kover(project(":feature:search"))
    kover(project(":feature:portfolio"))

    implementation(libs.dagger.hilt.core)
    ksp(libs.dagger.hilt.compiler)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.dotlottie.android)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}

kover.reports {
    filters {
        excludes {
            classes = listOf(
                "*Module*",
                "*Api*",
                "*Activity*",
                "*Compose*",
                "*Graph*",
            )
            annotatedBy(
                "androidx.compose.runtime.Composable",
                "androidx.compose.ui.tooling.preview.Preview",
                "dagger.hilt.android.HiltAndroidApp"
            )
        }
    }

    verify {
        rule {
            bound {
//                minValue.set(80)
            }
        }
    }
}