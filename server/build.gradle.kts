plugins {
    id("org.jetbrains.kotlin.jvm")
    application
}
kotlin { jvmToolchain(17) }
dependencies {
    implementation(project(":shared"))
    implementation("org.xerial:sqlite-jdbc:3.46.1.0")
}
application { mainClass.set("com.mir2.server.Mir2ServerKt") }
