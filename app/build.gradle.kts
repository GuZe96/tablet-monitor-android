plugins {
    id("com.android.application") // AGP 9 includes Kotlin
}

android {
    namespace = "it.tabletmonitor"
    compileSdk = 37
    defaultConfig {
        applicationId = "it.tabletmonitor"
        minSdk = 30
        targetSdk = 36
        versionCode = 4
        versionName = "1.3.0"
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
