package io.xpatch.ui.screens

internal fun patchVersionName(target: PatchTarget): String = when (target) {
    is PatchTarget.Installed -> target.app.versionName
    is PatchTarget.FromFile -> target.versionName.orEmpty()
}

internal fun patchVersionCode(target: PatchTarget): Long = when (target) {
    is PatchTarget.Installed -> target.app.versionCode
    is PatchTarget.FromFile -> target.versionCode ?: 0L
}

internal fun patchSourceKey(target: PatchTarget): String = when (target) {
    is PatchTarget.Installed -> listOf(
        "installed",
        target.app.packageName,
        target.app.versionCode.toString(),
        target.app.versionName,
        target.app.apkPath.orEmpty(),
    ).joinToString("|")

    is PatchTarget.FromFile -> listOf(
        "file",
        target.file.absolutePath,
        target.file.length().toString(),
        target.file.lastModified().toString(),
    ).joinToString("|")
}
