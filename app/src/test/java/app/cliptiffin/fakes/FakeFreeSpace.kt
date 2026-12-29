package app.cliptiffin.fakes

import app.cliptiffin.files.FreeSpace

class FakeFreeSpace(var bytes: Long = 1L shl 40) : FreeSpace {
    override fun bytes(): Long = bytes
}
