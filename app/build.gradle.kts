plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.siduri.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.siduri.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 21
        versionName = "0.10.0"
    }

    signingConfigs {
        // A fixed debug key in the repo so every CI build installs over the previous one.
        getByName("debug") {
            storeFile = rootProject.file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }

    // Prayer engine + texts fetched by tools/fetch-engine.sh (not stored in git).
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("engine"))
}

val fetchEngine by tasks.registering(Exec::class) {
    description = "Downloads the siduron prayer engine into build/engine"
    commandLine("bash", rootProject.file("tools/fetch-engine.sh").absolutePath)
    outputs.dir(layout.buildDirectory.dir("engine"))
    outputs.upToDateWhen { file("build/engine/siddur/js/services.js").exists() }
}
tasks.named("preBuild") { dependsOn(fetchEngine) }

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.glance:glance-material3:1.1.1")
    implementation("com.kosherjava:zmanim:2.5.0")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.3")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
