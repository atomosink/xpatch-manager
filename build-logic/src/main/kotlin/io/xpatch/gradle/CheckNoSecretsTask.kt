package io.xpatch.gradle

import java.util.zip.ZipFile
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

@DisableCachingByDefault(because = "只对产物做密钥条目断言，没有可缓存的输出")
abstract class CheckNoSecretsTask : DefaultTask() {

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val apk: RegularFileProperty

    @get:Input
    abstract val forbiddenSuffixes: ListProperty<String>

    @TaskAction
    fun run() {
        val file = apk.get().asFile
        if (!file.isFile) throw GradleException("APK 不存在：${file.absolutePath}")
        val suffixes = forbiddenSuffixes.get()
        val hits = mutableListOf<String>()
        ZipFile(file).use { zip ->
            zip.entries().asSequence().forEach { entry ->
                if (entry.isDirectory) return@forEach
                val name = entry.name.lowercase()
                if (suffixes.any { name.endsWith(it) }) hits += entry.name
            }
        }
        if (hits.isNotEmpty()) {
            throw GradleException(
                "产物含签名密钥条目，禁止发布：\n" + hits.joinToString("\n") { "  - $it" }
            )
        }
        logger.lifecycle("checkNoSecrets: OK，产物未包含密钥类条目")
    }
}
