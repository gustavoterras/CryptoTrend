plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.jetbrains.kotlin.android)
    alias(libs.plugins.dagger.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kover)
}

android {
    namespace = "br.com.terras.app.cryptotrend.data.coingecko"
    compileSdk = 34

    defaultConfig {
        minSdk = 26
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        val envFile = rootProject.file(".env")
        val envMap = if (envFile.exists()) {
            envFile.readLines()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") && it.contains("=") }
                .associate { line ->
                    val idx = line.indexOf('=')
                    line.substring(0, idx).trim() to line.substring(idx + 1).trim().trim('"', '\'')
                }
        } else {
            emptyMap()
        }
        val coinGeckoBaseUrl = listOf(
            System.getenv("COINGECKO_BASE_URL"),
            envMap["COINGECKO_BASE_URL"]
        ).firstOrNull { !it.isNullOrBlank() }
            ?.trim()
            .orEmpty()
            .ifEmpty { "https://api.coingecko.com/api/" }
            .let { if (it.endsWith("/")) it else "$it/" }
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
        val coinGeckoApiKey = listOf(
            System.getenv("COINGECKO_API_KEY"),
            envMap["COINGECKO_API_KEY"]
        ).firstOrNull { !it.isNullOrBlank() }
            ?.trim()
            .orEmpty()
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")

        release {
            buildConfigField("String", "BASE_API_URL", "\"$coinGeckoBaseUrl\"")
            buildConfigField("String", "API_TOKEN", "\"$coinGeckoApiKey\"")
        }
        debug {
            buildConfigField("String", "BASE_API_URL", "\"$coinGeckoBaseUrl\"")
            buildConfigField("String", "API_TOKEN", "\"$coinGeckoApiKey\"")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(project(":core:network"))
    implementation(project(":core:database"))
    implementation(libs.dagger.hilt.core)
    ksp(libs.dagger.hilt.compiler)
    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.coroutines)
}
