buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        // Dépendances optionnelles utilisées par les services internes d'AGP 9.5.3
        // lorsqu'elles ne sont pas exposées par le classloader du plugin.
        classpath("com.android.tools.analytics-library:tracker:32.5.3")
        classpath("com.google.crypto.tink:tink:1.7.0")
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
