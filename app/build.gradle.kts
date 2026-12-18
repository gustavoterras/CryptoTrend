import com.google.firebase.appdistribution.gradle.AppDistributionExtension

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
        val admobAppId = (findProperty("ADMOB_APP_ID")?.toString()
            ?: System.getenv("ADMOB_APP_ID"))
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "ca-app-pub-3940256099942544~3347511713"
        val admobBannerAdUnitId = (findProperty("ADMOB_BANNER_AD_UNIT_ID")?.toString()
            ?: System.getenv("ADMOB_BANNER_AD_UNIT_ID"))
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "ca-app-pub-3940256099942544/6300978111"
        val admobRewardedAdUnitId = (findProperty("ADMOB_REWARDED_AD_UNIT_ID")?.toString()
            ?: System.getenv("ADMOB_REWARDED_AD_UNIT_ID"))
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "ca-app-pub-3940256099942544/5224354917"
        manifestPlaceholders["admobAppId"] = admobAppId
        buildConfigField("String", "ADMOB_BANNER_AD_UNIT_ID", "\"${admobBannerAdUnitId.replace("\\", "\\\\").replace("\"", "\\\"")}\"")
        buildConfigField("String", "ADMOB_REWARDED_AD_UNIT_ID", "\"${admobRewardedAdUnitId.replace("\\", "\\\\").replace("\"", "\\\"")}\"")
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

        val configureAppDistribution: AppDistributionExtension.() -> Unit = {
            appId = "1:942204810323:android:ef2eb8ae55a51e16fdc2a6"
            artifactType = findProperty("artifactType")?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                ?: System.getenv("FIREBASE_ARTIFACT_TYPE")?.trim()?.takeIf { it.isNotEmpty() }
                ?: "APK"
            val customReleaseNotes = findProperty("releaseNotes")?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                ?: System.getenv("FIREBASE_RELEASE_NOTES")?.trim()?.takeIf { it.isNotEmpty() }
            if (customReleaseNotes != null) {
                releaseNotes = customReleaseNotes
            }
            val customGroups = listOf(
                findProperty("groups")?.toString(),
                System.getenv("FIREBASE_TESTER_GROUPS"),
                System.getenv("FIREBASE_TESTER_GROUP"),
                System.getenv("FIREBASE_GROUPS"),
                System.getenv("TESTER_GROUPS"),
                System.getenv("FIREBASE_APP_DISTRIBUTION_GROUPS")
            ).firstNotNullOfOrNull { it?.trim()?.takeIf { value -> value.isNotEmpty() } }
            if (customGroups != null) {
                groups = customGroups
            }
            val customTesters = listOf(
                findProperty("testers")?.toString(),
                System.getenv("FIREBASE_TESTERS"),
                System.getenv("TESTERS")
            ).firstNotNullOfOrNull { it?.trim()?.takeIf { value -> value.isNotEmpty() } }
            if (customTesters != null) {
                testers = customTesters
            }
            val credentialsFile = findProperty("serviceCredentialsFile")?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                ?: System.getenv("GOOGLE_APPLICATION_CREDENTIALS")?.trim()?.takeIf { it.isNotEmpty() }
            if (credentialsFile != null) {
                serviceCredentialsFile = credentialsFile
            }
        }

        release {
            isMinifyEnabled = false
            buildConfigField("String", "CI_APP_CHECK_DEBUG_TOKEN", "\"\"")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            configure<AppDistributionExtension>(configureAppDistribution)
        }
        debug {
            signingConfig = signingConfigs.getByName("debugConfig")
            buildConfigField("String", "CI_APP_CHECK_DEBUG_TOKEN", "\"$ciAppCheckDebugToken\"")
            configure<AppDistributionExtension>(configureAppDistribution)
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
}

dependencies {
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.ai)
    implementation(libs.firebase.analytics) {
        version { strictly("22.2.0") }
    }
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
    implementation(project(":data:rssfeeds"))
    implementation(project(":data:onchain"))
    implementation(project(":feature:favorites"))
    implementation(project(":feature:feeds"))
    implementation(project(":feature:coins"))
    implementation(project(":feature:search"))
    implementation(project(":feature:portfolio"))

    kover(project(":core:common"))
    kover(project(":core:database"))
    kover(project(":data:coingecko"))
    kover(project(":data:coinbase"))
    kover(project(":data:rssfeeds"))
    kover(project(":data:onchain"))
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
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.play.services.code.scanner)
    implementation(libs.play.services.ads)
    implementation(libs.dotlottie.android)

    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.coroutines)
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