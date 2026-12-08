package io.xpatch.data

import android.content.Context
import io.xpatch.patch.PatchService
import io.xpatch.patch.SilentInstaller

class ManagerServices(appContext: Context) {

    val context: Context = appContext.applicationContext

    init {
        io.xpatch.patch.ShizukuBridge.init(context)
    }

    val registry: ShellRegistry = ShellRegistry(context)

    val files: ShellFiles = ShellFiles(context, registry)

    val commands: ShellCommands = ShellCommands(context, registry)

    val repository: ManagerRepository = ManagerRepository(context)

    val settingsStore: SettingsStore = SettingsStore(context)

    val repoStore: RepoStore = RepoStore(context)

    val backupArchive: BackupArchive = BackupArchive(context)

    val exportStore: ExportStore = ExportStore(context)

    val patchService: PatchService = PatchService(context)

    val signatureStore: SignatureStore = SignatureStore(context)

    val historyStore: PatchHistoryStore = PatchHistoryStore(context)

    val selectionStore: UserSelectionStore = UserSelectionStore(context)

    val userPackages: UserPackages = UserPackages(commands, context.packageManager)

    val scopeWriter: ScopeFileWriter = ScopeFileWriter(context, this)

    val installer: SilentInstaller = SilentInstaller(context, this)

    fun scopeStoreOf(userId: Int): ScopeStore = ScopeStore(context, userId)

    companion object {
        @Volatile
        private var shared: ManagerServices? = null

        fun of(context: Context): ManagerServices {
            val app = context.applicationContext
            shared?.let { return it }
            return synchronized(this) {
                shared ?: ManagerServices(app).also { shared = it }
            }
        }
    }
}
