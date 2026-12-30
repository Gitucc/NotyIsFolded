plugins {
    id("com.android.application") version "9.5.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0"
    id("org.jetbrains.kotlin.plugin.serialization") version "2.5.0"
}

val buildNumber = providers.gradleProperty("notyVersionCode").orElse("13").get().toInt()
val miuixVersion = "0.9.5-rc07"
val licenseMetadata = tasks.register<Jar>("licenseMetadata") {
    destinationDirectory.set(layout.buildDirectory.dir("intermediates/licenseMetadata"))
    into("META-INF/notyisfolded") {
        from(rootProject.file("LICENSE"), rootProject.file("THIRD_PARTY_NOTICES.md"))
        from(rootProject.file("licenses")) { into("licenses") }
    }
}

android {
    namespace = "io.github.gitucc.NotyIsFolded"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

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
    val keystoreFile = rootProject.file("keystore.properties")
    if (keystoreFile.isFile) {
        val signing = keystoreFile.readLines()
            .filter { it.isNotBlank() && !it.trimStart().startsWith("#") && '=' in it }
            .associate { it.substringBefore('=').trim() to it.substringAfter('=') }
        if (listOf("storeFile", "storePassword", "keyAlias", "keyPassword").all { !signing[it].isNullOrEmpty() }) {
            signingConfigs.create("release") {
                storeFile = rootProject.file(signing.getValue("storeFile").trim())
                storePassword = signing.getValue("storePassword")
                keyAlias = signing.getValue("keyAlias")
                keyPassword = signing.getValue("keyPassword")
                enableV3Signing = true
            }
            buildTypes {
                release {
                    signingConfig = signingConfigs.getByName("release")
                }
            }
        }
    }
}

dependencies {
    runtimeOnly(files(licenseMetadata))
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-preference-android:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-icons-symbol-android:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-nav-android:$miuixVersion")
    compileOnly("io.github.libxposed:api:102.0.0")
    implementation("io.github.libxposed:service:102.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
}
