plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.pleurbebe.app"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.pleurbebe.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 4
        versionName = "1.2.0"
    }

    buildTypes {
        release {
            // MediaPipe utilise l'inspection de pile et JNI ; R8 provoque
            // "no caller found on the stack" à l'initialisation de Graph.
            // Pour ce prototype, on désactive la minification.
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    androidResources {
        noCompress += "tflite"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.mediapipe.tasks.audio)

    testImplementation(libs.junit)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

tasks.register("checkModelAsset") {
    val modelFile = layout.projectDirectory.file("src/main/assets/baby_cry_classifier.tflite")
    doLast {
        if (!modelFile.asFile.exists()) {
            logger.warn(
                "ATTENTION : app/src/main/assets/baby_cry_classifier.tflite est absent. " +
                    "L'application compilera, mais affichera un état d'erreur au démarrage de l'écoute. " +
                    "Copiez le modèle produit par etape1_colab.ipynb dans les assets."
            )
        }
    }
}

tasks.named("preBuild").configure {
    dependsOn("checkModelAsset")
}

// AGP 9.5 (built-in Kotlin) compile les tests dans built_in_kotlinc mais ne les
// ajoute pas toujours au runtime classpath de la tâche Test. On ajoute le dossier
// de sortie explicitement pour que JUnit trouve les classes de test.
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    val variant = name.removePrefix("test").removeSuffix("UnitTest")
    val variantDir = variant.replaceFirstChar { it.lowercase() }
    classpath += files(
        layout.buildDirectory.dir(
            "intermediates/built_in_kotlinc/${variantDir}UnitTest/compile${variant}UnitTestKotlin/classes"
        )
    )
}

