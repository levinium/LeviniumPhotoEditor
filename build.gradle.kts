import java.util.Properties

plugins {
    alias(libs.plugins.android).apply(false)
    alias(libs.plugins.kotlinCompose).apply(false)
    alias(libs.plugins.kotlinSerialization).apply(false)
    alias(libs.plugins.detekt).apply(false)
}

// Optional, per machine: `build.root=<folder>` in local.properties puts all build output there.
// Use it when the project sits in a synced folder (OneDrive locks and offloads build files).
val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
localProperties.getProperty("build.root")?.let { root ->
    allprojects {
        layout.buildDirectory.set(file("$root/${rootProject.name}/${project.name}"))
    }
}
