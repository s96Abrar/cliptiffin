package app.cliptiffin.fakes

import app.cliptiffin.core.MediaKind
import app.cliptiffin.files.MediaTarget
import java.io.FileDescriptor

/** Keeps everything in memory. [stuck]: uris whose delete answers false. [failing]: whose delete throws. [calls] lists what was asked, in order. */
class FakeMediaTarget : MediaTarget {
    val files = mutableMapOf<String, Long>()
    val pending = mutableSetOf<String>()
    val stuck = mutableSetOf<String>()
    val failing = mutableSetOf<String>()
    var beforeDelete: suspend (String) -> Unit = {}
    val calls = mutableListOf<String>()
    val sizes = mutableMapOf<String, Long>()

    override suspend fun createPending(kind: MediaKind, fileName: String, mime: String): String {
        calls += "create $fileName"
        // Like the gallery: a name that is taken gets a new address.
        val names = sequenceOf(fileName) + generateSequence(2) { it + 1 }.map { "$fileName#$it" }
        return names.map { "content://fake/$it" }.first { it !in files && it !in pending }.also { pending += it }
    }

    override suspend fun <T> write(uri: String, block: suspend (FileDescriptor) -> T): T {
        calls += "write $uri"
        return block(FileDescriptor())
    }

    override suspend fun <T> read(uri: String, block: suspend (FileDescriptor) -> T): T? {
        calls += "read $uri"
        return if (uri in files) block(FileDescriptor()) else null
    }

    override suspend fun finish(uri: String): Long {
        calls += "finish $uri"
        pending -= uri
        val size = sizes[uri] ?: 0L
        files[uri] = size
        return size
    }

    override suspend fun delete(uri: String): Boolean {
        calls += "delete $uri"
        beforeDelete(uri)
        if (uri in failing) throw IllegalStateException("the gallery is not in the mood")
        if (uri in stuck) return false
        pending -= uri
        files -= uri
        return true
    }

    override suspend fun exists(uri: String): Boolean = uri in files || uri in pending

    override suspend fun pendingUris(): List<String> = pending.toList()

    override suspend fun allUris(): List<String> = (files.keys + pending).toList()
}
