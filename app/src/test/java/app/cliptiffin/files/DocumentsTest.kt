package app.cliptiffin.files

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

/** A place such as Downloads or a cloud folder, with one document in it. */
class OneDocument : ContentProvider() {
    override fun onCreate() = true
    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor =
        MatrixCursor(arrayOf(OpenableColumns.SIZE)).apply { if (file.exists()) addRow(arrayOf(file.length())) }
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (!opens) throw FileNotFoundException()
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
    }
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method != "android:deleteDocument") return null
        if (!deletes) throw UnsupportedOperationException()
        file.delete()
        return Bundle()
    }
    override fun getType(uri: Uri) = "application/json"
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0

    companion object {
        lateinit var file: File
        var opens = true
        var deletes = true
    }
}

@RunWith(RobolectricTestRunner::class)
class DocumentsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val document = DocumentsContract.buildDocumentUri("test.documents", "1")

    /** Android's dialog has made the file already, and it is empty. */
    @Before
    fun place() {
        Robolectric.buildContentProvider(OneDocument::class.java).create("test.documents")
        OneDocument.file = File(context.cacheDir, "document").apply { writeText("") }
        OneDocument.opens = true
        OneDocument.deletes = true
    }

    private suspend fun write(full: Boolean = false) = context.contentResolver.writeDocument(document) {
        it.write("half".encodeToByteArray())
        if (full) throw IOException("No space left on device")
        it.write(" and half".encodeToByteArray())
        7
    }

    @Test
    fun `TC-SET-8 a whole document`() = runTest {
        OneDocument.file.writeText("something much longer that was there before")
        assertThat(write()).isEqualTo(Written.Complete(7))
        assertThat(OneDocument.file.readText()).isEqualTo("half and half")
    }

    @Test
    fun `TC-SET-8 a full phone leaves no half document`() = runTest {
        assertThat(write(full = true)).isEqualTo(Written.NotAtAll)
        assertThat(OneDocument.file.exists()).isFalse()
    }

    @Test
    fun `TC-SET-8 where nothing can be deleted the owner hears of the half`() = runTest {
        OneDocument.deletes = false
        assertThat(write(full = true)).isEqualTo(Written.Partly)
    }

    @Test
    fun `TC-SET-8 one that can't be opened leaves no empty document, and an earlier file alone`() = runTest {
        OneDocument.opens = false
        assertThat(write()).isEqualTo(Written.NotAtAll)
        assertThat(OneDocument.file.exists()).isFalse()
        OneDocument.file.writeText("an earlier library")
        assertThat(write()).isEqualTo(Written.NotAtAll)
        assertThat(OneDocument.file.readText()).isEqualTo("an earlier library")
    }
}
