package app.cliptiffin.files

import java.io.File

/** One working folder per job, named by the job's number. */
class WorkDirs(private val root: File) {
    fun dirFor(jobId: Long): File = File(root, "$jobId").apply { mkdirs() }

    fun clear(jobId: Long) {
        File(root, "$jobId").deleteRecursively()
    }

    /** Removes folders that no active job uses and that are older than [olderThan]. An unknown name is not active. */
    fun clearOrphans(activeJobIds: Set<Long>, olderThan: Long) {
        root.listFiles().orEmpty().filter { it.isDirectory }.forEach { dir ->
            val active = dir.name.toLongOrNull()?.let { it in activeJobIds } ?: false
            if (!active && dir.lastModified() < olderThan) dir.deleteRecursively()
        }
    }
}
