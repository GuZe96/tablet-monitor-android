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
        versionCode = 6
        versionName = "1.4.0"
    }
    testOptions.unitTests.isReturnDefaultValues = true // clock and log do nothing in the tests
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
