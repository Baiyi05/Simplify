import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

val releaseSigningProperties = rootProject.file("keystore.properties").takeIf { it.isFile }?.let { file ->
    Properties().apply { file.inputStream().use { load(it) } }
}

android {
    namespace = "com.simplify.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.simplify.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        val aiUrl = providers.gradleProperty("aiBaseUrl")
            .orElse("https://simplify-backend-six.vercel.app/").get()
            .replace("\\", "\\\\").replace("\"", "\\\"")
        buildConfigField("String", "AI_BASE_URL", "\"$aiUrl\"")
        buildConfigField("boolean", "USE_FAKE_AI", providers.gradleProperty("useFakeAi").orElse("false").get().toBooleanStrict().toString())
        buildConfigField("boolean", "USE_FAKE_AUTH", providers.gradleProperty("useFakeAuth").orElse("false").get().toBooleanStrict().toString())
        // Public client configuration; never put a Google secret or service_role key here.
        val authDefaults = mapOf(
            "SUPABASE_URL" to "https://ksnoxuwwckgghfzkiroj.supabase.co",
            "SUPABASE_PUBLISHABLE_KEY" to "sb_publishable_lJR10gdtP3BoNkSI6WINQQ_Es8NOaw6",
            "GOOGLE_WEB_CLIENT_ID" to "791818620495-51m0867sjjbm23pjkmskviamu7bu16ao.apps.googleusercontent.com",
        )
        authDefaults.forEach { (key, default) ->
            val value = providers.gradleProperty(key).orElse(default).get()
                .replace("\\", "\\\\").replace("\"", "\\\"")
            buildConfigField("String", key, "\"$value\"")
        }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        releaseSigningProperties?.let { credentials ->
            create("release") {
                fun required(name: String) = requireNotNull(credentials.getProperty(name)) { "Missing release signing property: $name" }
                storeFile = rootProject.file(required("storeFile"))
                storePassword = required("storePassword")
                keyAlias = required("keyAlias")
                keyPassword = required("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            if (releaseSigningProperties != null) signingConfig = signingConfigs.getByName("release")
            proguardFiles("proguard-rules.pro")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(libs.androidx.work)
    testImplementation(libs.androidx.work.testing)
    implementation(libs.supabase.auth)
    implementation(libs.ktor.client.android)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)
    testImplementation(libs.ktor.client.mock)
    implementation(libs.okhttp)
    implementation(libs.moshi.kotlin)
    testImplementation(libs.okhttp.mockwebserver)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.pdfbox.android)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
