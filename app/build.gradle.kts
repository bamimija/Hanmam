// 추가
import java.util.Properties
val properties = Properties()
properties.load(rootProject.file("local.properties").inputStream())


plugins {
    alias(libs.plugins.android.application)

    id("com.google.gms.google-services")  // 추가
}

android {
    namespace = "com.example.hanmamtest"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.hanmamtest"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // 추가
        manifestPlaceholders["NAVER_CLIENT_ID"] = properties["NAVER_CLIENT_ID"] as String
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.constraintlayout)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)

    // 네이버 지도 SDK (최신 안정화 버전 기준)
    implementation("com.naver.maps:map-sdk:3.23.2")

    // 위치 추적(FusedLocationSource)을 위한 Play Services Location
    implementation("com.google.android.gms:play-services-location:21.3.0")

    implementation(platform("com.google.firebase:firebase-bom:33.10.0"))  // 추가
    implementation("com.google.firebase:firebase-firestore-ktx")
    implementation("com.google.firebase:firebase-analytics")  // 추가\

    implementation("com.google.android.material:material:1.12.0")
}