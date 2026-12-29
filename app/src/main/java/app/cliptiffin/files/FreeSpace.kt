package app.cliptiffin.files

import android.content.Context
import android.os.StatFs

interface FreeSpace {
    fun bytes(): Long
}

class PhoneFreeSpace(context: Context) : FreeSpace {
    private val folder = context.filesDir.path

    override fun bytes(): Long = StatFs(folder).availableBytes
}
