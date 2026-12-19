import java.io.FileInputStream
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

fun buildMinuteVersionCode(): Int {
    val t = OffsetDateTime.now(ZoneOffset.ofHours(8))
    return (t.year - 2026) * 100_000_000 + t.monthValue * 1_000_000 + t.dayOfMonth * 10_000 + t.hour * 100 + t.minute
}

val keyPropertiesFile = rootProject.file("key.properties")
val keyProperties = Properties()
if (keyPropertiesFile.exists()) {
    FileInputStream(keyPropertiesFile).use { keyProperties.load(it) }
}

val localPropsFile = rootProject.file("local.properties")
val localProps = Properties()
if (localPropsFile.exists()) {
    FileInputStream(localPropsFile).use { localProps.load(it) }
}

val isPublicRelease = project.findProperty("yumaoPublicRelease")
    ?.toString()
    ?.equals("true", ignoreCase = true) == true

fun propOrDefault(key: String, fallback: String = "", isSecret: Boolean = false): String {
    if (isSecret && isPublicRelease) return "\"\""
    val raw = (localProps.getProperty(key) ?: fallback).trim()
    val escaped = raw.replace("\\", "\\\\").replace("\"", "\\\"")
    return "\"$escaped\""
}

android {
    namespace = "io.github.ccch1mneyyy.dsh_app.fish.anchor"
    compileSdk = 34

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        applicationId = "io.github.ccch1mneyyy.dsh_app.fish.anchor"
        minSdk = 26
        targetSdk = 34
        versionCode = buildMinuteVersionCode()
        versionName = "26.12.0-fish-anchor"

        buildConfigField("String", "PRESET_PC_PRIMARY_HOST", propOrDefault("YUMAO_PC_PRIMARY_HOST", "laptop-hanac4q6.tailc51dda.ts.net"))
        buildConfigField("String", "PRESET_PC_PRIMARY_PORT", propOrDefault("YUMAO_PC_PRIMARY_PORT", "443"))
        buildConfigField("String", "PRESET_PC_LAN_HOSTS", propOrDefault("YUMAO_PC_LAN_HOSTS", "192.168.1.5:8765,192.168.1.127:8765"))
        buildConfigField("String", "PRESET_PC_TOKEN", propOrDefault("YUMAO_PC_TOKEN", "", isSecret = true))
        buildConfigField("String", "PRESET_API_BASE_URL", propOrDefault("YUMAO_API_BASE_URL", ""))
        buildConfigField("String", "PRESET_API_KEY", propOrDefault("YUMAO_API_KEY", "", isSecret = true))
        buildConfigField("String", "PRESET_API_MODEL", propOrDefault("YUMAO_API_MODEL", ""))
    }

    signingConfigs {
        if (keyPropertiesFile.exists() && !keyProperties.getProperty("storeFile").isNullOrBlank()) {
            create("release") {
                storeFile = file(keyProperties.getProperty("storeFile"))
                storePassword = keyProperties.getProperty("storePassword")
                keyAlias = keyProperties.getProperty("keyAlias")
                keyPassword = keyProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (keyPropertiesFile.exists() && !keyProperties.getProperty("storeFile").isNullOrBlank()) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/DEPENDENCIES", "/META-INF/LICENSE*", "/META-INF/NOTICE*")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

dependencies {
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    testImplementation("junit:junit:4.13.2")
}
