// Renders the app's screens to PNG on a desktop JVM: ./gradlew :preview:shots
plugins {
    kotlin("jvm")
    kotlin("plugin.compose")
    id("org.jetbrains.compose")
}
sourceSets.main { kotlin.srcDir("../app/src/main/java/top/maxims/couchdrums/ui"); kotlin.srcDir("../app/src/main/java/top/maxims/couchdrums/core") }
dependencies { implementation(compose.desktop.currentOs); implementation(compose.material3) }
tasks.register<JavaExec>("shots") {
    mainClass = "ShotsKt"; classpath = sourceSets.main.get().runtimeClasspath; maxHeapSize = "1500m"
    args(rootProject.file("shots").path, rootProject.file("app/src/main/res/font").path)
}
// The promo video and the store pictures: ./gradlew :preview:promo -Pwhat="frames 0 100"
tasks.register<JavaExec>("promo") {
    mainClass = "PromoKt"; classpath = sourceSets.main.get().runtimeClasspath; maxHeapSize = "1200m"
    setArgs(listOf(rootProject.file("promo/out").path, rootProject.file("app/src/main/res/font").path))
    args((findProperty("what") as String? ?: "phone").split(" "))
}
