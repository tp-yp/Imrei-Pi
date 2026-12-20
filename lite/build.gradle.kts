// "אמרי פי" for Android 4.4 (KitKat, API 19): a one-off edition for older phones.
// No Compose/Glance/AndroidX (they need API 21+). The whole UI is a single WebView
// page; the siduron engine and the reader are transpiled to ES5 by lite/web/build.js.
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.siduri.lite"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.siduri.lite"
        minSdk = 19
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    signingConfigs {
        getByName("debug") {
            storeFile = rootProject.file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug { signingConfig = signingConfigs.getByName("debug") }
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { buildConfig = true }
    lint { abortOnError = false; checkReleaseBuilds = false }

    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("web"))
}

val fetchEngine by tasks.registering(Exec::class) {
    description = "Downloads the siduron prayer engine into app/build/engine"
    commandLine("bash", rootProject.file("tools/fetch-engine.sh").absolutePath)
}

val buildWeb by tasks.registering(Exec::class) {
    description = "Transpiles the engine, reader and lite UI to ES5 into lite/build/web"
    dependsOn(fetchEngine)
    val web = file("web")
    inputs.dir(file("web/src"))
    inputs.dir(rootProject.file("app/src/main/assets/siddur"))
    inputs.dir(rootProject.file("app/build/engine"))
    outputs.dir(layout.buildDirectory.dir("web"))
    workingDir = web
    commandLine("bash", "-c", "[ -d node_modules ] || npm ci --silent; node build.js")
}
tasks.named("preBuild") { dependsOn(buildWeb) }

dependencies {
    implementation("com.kosherjava:zmanim:2.5.0")
    testImplementation("junit:junit:4.13.2")
}
