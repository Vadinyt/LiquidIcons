plugins { id("com.android.application") }
android {
    namespace = "io.github.vadinyt.liquidicons"
    compileSdk { version = release(37) { minorApiLevel = 0 } }
    defaultConfig {
        applicationId = "io.github.vadinyt.liquidicons"
        minSdk = 26
        targetSdk = 37
        versionCode = 3
        versionName = "1.2.0"
    }
    buildTypes {
        release { isMinifyEnabled = false; isCrunchPngs = false }
        debug { isCrunchPngs = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { abortOnError = true }
}
dependencies { testImplementation("junit:junit:4.13.2") }
