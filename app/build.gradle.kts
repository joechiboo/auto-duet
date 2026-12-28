plugins {
    id("com.android.application")
}

android {
    namespace = "com.joechiboo.cardeduet"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.joechiboo.cardeduet"
        minSdk = 29
        // 34：設定畫面不必處理 35 起強制的全螢幕延伸；僅自用側載，不受上架門檻限制
        targetSdk = 34
        versionCode = 1
        versionName = "0.1"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
