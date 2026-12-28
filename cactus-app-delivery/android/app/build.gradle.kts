import java.util.Properties

plugins {
    id("com.android.application")
    // The Flutter Gradle Plugin must be applied after the Android and Kotlin Gradle plugins.
    id("dev.flutter.flutter-gradle-plugin")
}

fun propriedades(arquivo: File) = Properties().apply {
    if (arquivo.exists()) arquivo.reader(Charsets.UTF_8).use { load(it) }
}

// Lojista (white label): gravado por tool/loja.py; sem o arquivo vale o app padrão.
val loja = propriedades(rootProject.file("loja.properties"))
// Assinatura de publicação: arquivo e keystore ficam fora do git.
val chave = propriedades(rootProject.file((findProperty("lojaKeyProperties") as String?) ?: "key.properties"))

android {
    namespace = "br.com.cactusdigital.cactus_delivery"
    compileSdk = flutter.compileSdkVersion
    ndkVersion = flutter.ndkVersion

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    defaultConfig {
        applicationId = loja.getProperty("applicationId", "br.com.cactusdigital.cactus_delivery")
        manifestPlaceholders["appName"] = loja.getProperty("nome", "Cactus Delivery")
        // You can update the following values to match your application needs.
        // For more information, see: https://flutter.dev/to/review-gradle-config.
        minSdk = flutter.minSdkVersion
        targetSdk = flutter.targetSdkVersion
        versionCode = flutter.versionCode
        versionName = flutter.versionName
    }

    signingConfigs {
        if (!chave.isEmpty) {
            create("release") {
                storeFile = rootProject.file(chave.getProperty("storeFile"))
                storePassword = chave.getProperty("storePassword")
                keyAlias = chave.getProperty("keyAlias")
                keyPassword = chave.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // sem key.properties assina com a chave de debug (só para testes; a Play recusa)
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

flutter {
    source = "../.."
}
