plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    // Phone and watch MUST share this id (and be signed with the same key) for the Data Layer to connect them.
    namespace = "com.rrrrobert.watchbattery"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.rrrrobert.watchbattery"
        minSdk = 30
        targetSdk = 34
        versionCode = 8
        versionName = "1.7"
    }

    // CI supplies a stable keystore via env vars so every build is signed with the same key
    // (needed to update the installed app, and for phone and watch to be trusted as a pair).
    // Without them (local builds) the normal debug key is used.
    val ciKeystore: String? = System.getenv("KEYSTORE_FILE")
    signingConfigs {
        if (ciKeystore != null) {
            create("ci") {
                storeFile = file(ciKeystore)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            if (ciKeystore != null) signingConfig = signingConfigs.getByName("ci")
        }
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    sourceSets["main"].java.srcDir("../shared/src/main/kotlin")
}

dependencies {
    implementation("com.google.android.gms:play-services-wearable:18.2.0")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
}
