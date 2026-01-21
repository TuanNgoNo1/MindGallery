plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.kapt") // kapt for room


}

android {
    namespace = "com.example.mindgallery"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.mindgallery"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    buildFeatures {
        viewBinding = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

}

dependencies {
        // Core + UI
        implementation("androidx.core:core-ktx:1.17.0")
        implementation("androidx.appcompat:appcompat:1.7.1")
        implementation("com.google.android.material:material:1.13.0")
        implementation("androidx.fragment:fragment-ktx:1.8.9")
        implementation("androidx.activity:activity-ktx:1.11.0")
        implementation("androidx.recyclerview:recyclerview:1.4.0")
        implementation("androidx.constraintlayout:constraintlayout:2.2.1")
        implementation("androidx.exifinterface:exifinterface:1.4.1")

        // Lifecycle + ViewModel
        implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
        implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")

        // Media3 (ExoPlayer)
        implementation("androidx.media3:media3-exoplayer:1.8.0")
        implementation("androidx.media3:media3-ui:1.8.0")
        implementation("androidx.media3:media3-common:1.8.0")

        // Paging
        implementation("androidx.paging:paging-runtime:3.3.6")

        // Room
        implementation("androidx.room:room-runtime:2.8.2")
        implementation("androidx.room:room-ktx:2.8.2")
        kapt("androidx.room:room-compiler:2.8.2")

        // WorkManager
        implementation("androidx.work:work-runtime-ktx:2.10.5")

        implementation("androidx.appcompat:appcompat:1.7.1")

        // Coil
        implementation("io.coil-kt:coil:2.7.0")
        implementation("io.coil-kt:coil-video:2.7.0") // lấy frame preview cho video

        // Material Components
        implementation("com.google.android.material:material:1.13.0")

        implementation("com.github.bumptech.glide:glide:4.16.0")
        kapt("com.github.bumptech.glide:compiler:4.16.0")

        implementation("androidx.datastore:datastore-preferences:1.0.0")

        implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")



}
