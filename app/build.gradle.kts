import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
val testApp = "ca-app-pub-3940256099942544~3347511713"
val testBanner = "ca-app-pub-3940256099942544/9214589741"
val ads = Properties().apply {
    val config = rootProject.file("vozo-ads.properties")
    if (config.isFile) config.inputStream().use { load(it) }
}
android {
    namespace = "app.hopnote"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.aistudio.vozo.kdnoqm"
        minSdk = 29
        targetSdk = 36
        versionCode = providers.gradleProperty("vozoVersionCode").orNull?.toInt() ?: 220
        versionName = "2.2"
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".preview"
            manifestPlaceholders["admobAppId"] = testApp
            buildConfigField("String","BANNER_ID","\"$testBanner\"")
        }
        release {
            manifestPlaceholders["admobAppId"] = ads.getProperty("admobAppId", testApp)
            buildConfigField("String","BANNER_ID","\"${ads.getProperty("admobBannerUnit", testBanner)}\"")
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { jvmToolchain(17) }
dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.06.01"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.fragment:fragment:1.8.8")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.foundation:foundation")
    implementation("com.google.android.gms:play-services-ads:24.9.0")
    implementation("com.google.android.ump:user-messaging-platform:4.0.0")
    testImplementation("junit:junit:4.13.2")
}
