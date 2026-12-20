plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.jetbrains.kotlin.android)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.serialization)
    alias(libs.plugins.dagger.hilt)
    alias(libs.plugins.kover)
    alias(libs.plugins.ksp)
}

android {
    namespace = "br.com.terras.app.cryptotrend.feature.people"
    compileSdk = 34

    defaultConfig {
        minSdk = 26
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
    }
}

dependencies {
    // implementation(platform(libs.firebase.bom))
    // implementation(libs.firebase.ai)
    implementation(project(":core:dsm"))
    implementation(project(":core:network"))
    implementation(project(":core:database"))
    implementation(project(":data:coingecko"))
    implementation(project(":data:coinbase"))
    implementation(project(":data:onchain"))
    implementation(project(":data:market"))
    implementation(project(":core:common"))
    implementation(libs.lottie.compose)
    implementation(libs.play.services.code.scanner)
    implementation(project(":core:navigation"))
    implementation(project(":feature:feeds"))
    implementation(project(":feature:search"))
    implementation(project(":feature:simbot"))
    implementation(libs.dagger.hilt.core)
    ksp(libs.dagger.hilt.compiler)
    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.turbine)
    testImplementation(libs.coroutines)
    testImplementation(libs.core.testing)
    androidTestImplementation(libs.androidx.junit)
}