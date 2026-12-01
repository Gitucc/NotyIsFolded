plugins {
    id("com.android.application") version "9.5.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21"
    id("org.jetbrains.kotlin.plugin.serialization") version "2.4.21"
}

val buildNumber = providers.gradleProperty("notyVersionCode").orElse("13").get().toInt()
val licenseMetadata = tasks.register<Jar>("licenseMetadata") {
    destinationDirectory.set(layout.buildDirectory.dir("intermediates/licenseMetadata"))
    into("META-INF/notyisfolded") {
        from(rootProject.file("LICENSE"), rootProject.file("THIRD_PARTY_NOTICES.md"))
        from(rootProject.file("licenses")) { into("licenses") }
    }
}

android {
    namespace = "io.github.gitucc.NotyIsFolded"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.gitucc.NotyIsFolded"
        minSdk = 34
        targetSdk = 37
        versionCode = buildNumber
        versionName = "0.1.${buildNumber - 1}"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    packaging {
        resources.merges += "META-INF/xposed/*"
    }
}

dependencies {
    runtimeOnly(files(licenseMetadata))
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.4")
    implementation("top.yukonga.miuix.kmp:miuix-preference-android:0.9.4")
    implementation("top.yukonga.miuix.kmp:miuix-nav:0.9.4")
    compileOnly("io.github.libxposed:api:102.0.0")
    implementation("io.github.libxposed:service:102.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
}
