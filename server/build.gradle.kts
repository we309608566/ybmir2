plugins {
    id("org.jetbrains.kotlin.jvm")
    application
}
kotlin { jvmToolchain(17) }
dependencies { implementation(project(":shared")) }
application { mainClass.set("com.mir2.server.Mir2ServerKt") }
