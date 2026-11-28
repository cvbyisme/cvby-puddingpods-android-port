plugins { id("com.android.application") }
android {
    namespace = "dev.cvby.puddingport"
    compileSdk = 35
    defaultConfig {
        applicationId = "dev.cvby.puddingport"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-dev"
    }
}
dependencies {
    compileOnly("de.robv.android.xposed:api:82")
    testImplementation("junit:junit:4.13.2")
}
