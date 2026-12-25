import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    application
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget = JvmTarget.JVM_17 }
}

application { mainClass = "app.wingpad.mock.MainKt" }

dependencies {
    implementation(project(":core"))
    implementation(libs.grpc.protobuf.lite)
    implementation(libs.grpc.okhttp)
}
