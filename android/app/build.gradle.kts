plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Varsayılan sunucu adresi: derlerken -PSUNUCU=... veya DEDOKISTAN_SUNUCU ortam değişkeni.
// Boşsa uygulama ilk açılışta adresi sorar.
val sunucu: String = (findProperty("SUNUCU") as String?) ?: System.getenv("DEDOKISTAN_SUNUCU") ?: ""
val surumKodu: Int = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "com.dedokistan.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dedokistan.app"
        minSdk = 26
        targetSdk = 35
        versionCode = surumKodu
        versionName = "1.0.$surumKodu"
        buildConfigField("String", "SUNUCU", "\"$sunucu\"")
    }

    signingConfigs {
        create("dedokistan") {
            storeFile = file("dedokistan.jks")
            storePassword = "dedokistan"
            keyAlias = "dedokistan"
            keyPassword = "dedokistan"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("dedokistan")
        }
        debug {
            signingConfig = signingConfigs.getByName("dedokistan")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    // Telefon ve PC sürümünün ortak kodu
    sourceSets["main"].java.srcDir("../ortak/kotlin")

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.animation:animation")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt.coil3:coil-compose:3.0.4")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.0.4")
    // Kripto cüzdan: anahtar türetme/imzalama ve QR kod
    implementation("org.web3j:crypto:4.9.8")
    implementation("com.google.zxing:core:3.5.3")
}
