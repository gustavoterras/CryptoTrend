plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.jetbrains.kotlin.android)
    alias(libs.plugins.dagger.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kover)
}

android {
    namespace = "br.com.terras.app.cryptotrend.data.newsapi"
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
        val newsApiKey = (System.getenv("NEWS_API_KEY") ?: envMap["NEWS_API_KEY"] ?: "")
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")

        release {
            buildConfigField("String", "BASE_API_URL", "\"https://newsapi.org/\"")
            buildConfigField("String", "API_TOKEN", "\"$newsApiKey\"")
        }
        debug {
            buildConfigField("String", "BASE_API_URL", "\"https://newsapi.org/\"")
            buildConfigField("String", "API_TOKEN", "\"$newsApiKey\"")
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
    implementation(libs.dagger.hilt.core)
    ksp(libs.dagger.hilt.compiler)
    testImplementation(libs.junit)
}
