plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.counterquote"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.counterquote"
        minSdk = 26
        targetSdk = 37
        versionCode = 4
        versionName = "1.2.0-winter"
        val identityOrigin = "https://counterquote-seeker.timelycello128.chatgpt.site"
        val rateOrigin = providers.gradleProperty("counterquote.rateOrigin")
            .orElse("https://raw.githubusercontent.com/qhuynguyen0812-cyber/counterquote/main/backend").get().trimEnd('/')
        require(rateOrigin.matches(Regex("""https://[A-Za-z0-9./_:-]+|http://127\.0\.0\.1:[0-9]+""")))
        buildConfigField("String", "RATE_ORIGIN", "\"" + rateOrigin + "\"")
        buildConfigField("String", "IDENTITY_ORIGIN", "\"" + identityOrigin + "\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    sourceSets.getByName("test").resources.srcDir("src/main/assets")

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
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
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.multimult)
    implementation(libs.seeker.connect)
    implementation(libs.seeker.connect.compose)
    implementation("com.google.crypto.tink:tink-android:1.24.0")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    implementation("com.google.zxing:core:3.5.4")

    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
