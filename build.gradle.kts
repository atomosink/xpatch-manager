import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.process.ExecOperations
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import javax.inject.Inject

plugins {
    id("com.android.application") version "9.1.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.10" apply false
}

val appBaseVersionName = "0.1.8-beta.3"

abstract class GitCommandValueSource : ValueSource<String, GitCommandValueSource.Parameters> {
    interface Parameters : ValueSourceParameters {
        val args: ListProperty<String>
        val workingDir: DirectoryProperty
    }

    @get:Inject
    abstract val execOperations: ExecOperations

    override fun obtain(): String {
        val output = ByteArrayOutputStream()

        execOperations.exec {
            commandLine("git", *parameters.args.get().toTypedArray())
            workingDir = parameters.workingDir.get().asFile
            standardOutput = output
            errorOutput = output
            isIgnoreExitValue = true
        }

        return output
            .toString(Charset.defaultCharset())
            .trim()
    }
}

fun git(vararg args: String) =
    providers.of(GitCommandValueSource::class) {
        parameters {
            this.args.set(args.toList())
            this.workingDir.set(layout.projectDirectory)
        }
    }

val gitCommitCount = git("rev-list", "--count", "HEAD").map { it.toIntOrNull() ?: 1 }
val gitShortHash = git("rev-parse", "--short=7", "HEAD").map { raw ->
    raw.trim().takeIf { it.length == 7 && it.all(Char::isLetterOrDigit) } ?: "unknown"
}
val gitExactTag = git("tag", "--points-at", "HEAD").map { raw ->
    raw.lineSequence()
        .map { it.trim() }
        .firstOrNull { it.length > 1 && (it[0] == 'v' || it[0] == 'V' || it[0].isDigit()) }
        ?: ""
}

val appVersionCode = gitCommitCount.get()
val appVersionName = gitExactTag.get()
    .removePrefix("v")
    .removePrefix("V")
    .ifBlank { "$appBaseVersionName.r$appVersionCode.${gitShortHash.get()}" }

extra.set("appVersionCode", appVersionCode)
extra.set("appVersionName", appVersionName)

allprojects {
    layout.buildDirectory.set(File(rootDir, "build-" + project.name))
}
