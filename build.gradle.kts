import java.util.concurrent.TimeUnit

plugins {
    id("com.android.application") version "9.1.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.10" apply false
}

val appBaseVersionName = "0.1.8-beta.3"

fun git(vararg args: String): String = runCatching {
    val process = ProcessBuilder(listOf("git") + args)
        .directory(rootDir)
        .redirectError(ProcessBuilder.Redirect.DISCARD)
        .start()
    val text = process.inputStream.bufferedReader().use { it.readText() }.trim()
    process.waitFor(30, TimeUnit.SECONDS)
    text
}.getOrDefault("")

val appVersionCode = git("rev-list", "--count", "HEAD").toIntOrNull() ?: 1

val shortHash = git("rev-parse", "--short=7", "HEAD").ifBlank { "unknown" }

val headTag = git("tag", "--points-at", "HEAD")
    .lineSequence()
    .map(String::trim)
    .firstOrNull { it.isNotEmpty() }
    .orEmpty()

val appVersionName = headTag
    .removePrefix("v")
    .removePrefix("V")
    .ifBlank { "$appBaseVersionName.r$appVersionCode.$shortHash" }

extra.set("appVersionCode", appVersionCode)
extra.set("appVersionName", appVersionName)

allprojects {
    layout.buildDirectory.set(File(rootDir, "build-" + project.name))
}