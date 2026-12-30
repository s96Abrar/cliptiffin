package app.cliptiffin.files

import java.io.File

/** One working folder per job, named by the job's number. */
class WorkDirs(private val root: File) {
    fun dirFor(jobId: Long): File = File(root, "$jobId").apply { mkdirs() }

    /** One at a time: a job that is being stopped and "Delete everything" may both want the same folder gone. */
    @Synchronized
    fun clear(jobId: Long) {
        File(root, "$jobId").deleteRecursively()
    }

    /** Everything a job has fetched so far. */
    fun bytesOf(jobId: Long): Long = File(root, "$jobId").listFiles().orEmpty().filter { it.name != QUALITY }.sumOf { it.length() }

    /** The jobs that have a folder. An unknown name is left out; [clearOrphans] removes it. */
    fun jobIds(): Set<Long> = root.list().orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

    /** Removes folders that no active job uses and that are older than [olderThan]. An unknown name is not active. */
    @Synchronized
    fun clearOrphans(activeJobIds: Set<Long>, olderThan: Long) {
        root.listFiles().orEmpty().filter { it.isDirectory }.forEach { dir ->
            val active = dir.name.toLongOrNull()?.let { it in activeJobIds } ?: false
            if (!active && dir.lastModified() < olderThan) dir.deleteRecursively()
        }
    }

    companion object {
        /** A file in the folder that says for which quality it was filled (DATA-3). */
        const val QUALITY = "quality"
    }
}
