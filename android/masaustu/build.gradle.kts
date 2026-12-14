import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Sunucu adresi: -PSUNUCU=..., DEDOKISTAN_SUNUCU değişkeni ya da android/sunucu.txt.
// Doluysa uygulama girişte sunucu sormaz, hep bu adresi kullanır.
val sunucu: String = listOf(
    findProperty("SUNUCU") as String?,
    System.getenv("DEDOKISTAN_SUNUCU"),
    rootProject.file("sunucu.txt").takeIf { it.exists() }?.readLines()?.map { it.trim() }?.firstOrNull { it.isNotEmpty() && !it.startsWith("#") },
).firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()
val surumKodu: Int = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

// Sürüm ve sunucu bilgisini koda gömen küçük dosya (Android'deki BuildConfig'in karşılığı)
val surumBilgisi by tasks.registering {
    val cikti = layout.buildDirectory.dir("uretilen/kotlin")
    val icerik = """
        package com.dedokistan.app

        object YapiBilgisi {
            const val SUNUCU = "$sunucu"
            const val SURUM_KODU = $surumKodu
            const val SURUM_ADI = "1.0.$surumKodu"
        }
    """.trimIndent()
    inputs.property("icerik", icerik)
    outputs.dir(cikti)
    doLast {
        val f = cikti.get().file("com/dedokistan/app/YapiBilgisi.kt").asFile
        f.parentFile.mkdirs()
        f.writeText(icerik)
    }
}

// 3D kukla (web/k3d): derlenmiş sayfa ve varlıklar jar'ın içine (k3d/ altında)
val k3dKopyala by tasks.registering(Sync::class) {
    from(rootProject.file("../web/k3d")) {
        include("index.html", "k3d.js", "v/**")
    }
    into(layout.buildDirectory.dir("k3d/k3d"))
}
sourceSets["main"].resources.srcDir(files(layout.buildDirectory.dir("k3d")).builtBy(k3dKopyala))

kotlin {
    sourceSets["main"].kotlin.srcDir("../ortak/kotlin")
    sourceSets["main"].kotlin.srcDir(surumBilgisi)
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.json:json:20240303")
    implementation("io.coil-kt.coil3:coil-compose:3.0.4")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.0.4")
    testImplementation(kotlin("test"))
}

compose.desktop {
    application {
        mainClass = "com.dedokistan.app.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Exe)
            packageName = "Dedokistan"
            packageVersion = "1.0.$surumKodu"
            description = "Dedokistan"
            vendor = "Dedokistan"
            modules("java.instrument", "java.management", "java.naming", "java.prefs", "java.sql", "jdk.crypto.ec", "jdk.httpserver", "jdk.unsupported")
            windows {
                iconFile.set(project.file("ikon.ico"))
                menuGroup = "Dedokistan"
                shortcut = true
                menu = true
                perUserInstall = true
                dirChooser = false
                upgradeUuid = "6f2b6c1e-6a0e-4d6f-9d2a-5d7c1b3e8a41"
            }
        }
        buildTypes.release.proguard { isEnabled.set(false) }
    }
}
