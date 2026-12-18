plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.shadow) apply false
}
subprojects {
    group = "dev.arpit"
    version = "0.2.0"
    repositories { mavenCentral() }
}
