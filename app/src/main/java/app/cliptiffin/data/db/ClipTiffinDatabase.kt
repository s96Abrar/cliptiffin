package app.cliptiffin.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/** SQLite before Android 12 accepts 999 values in one statement. Longer id lists are cut into pieces of this size. */
const val MAX_IDS = 500

@Database(
    entities = [ClipEntity::class, MediaFileEntity::class, JobEntity::class, TranscriptEntity::class,
        SegmentEntity::class, ClipFtsEntity::class, TrashEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class ClipTiffinDatabase : RoomDatabase() {
    abstract fun clips(): ClipDao
    abstract fun transfer(): TransferDao
    abstract fun library(): LibraryDao
    abstract fun media(): MediaDao
    abstract fun jobs(): JobDao
    abstract fun transcripts(): TranscriptDao
    abstract fun search(): SearchDao
    abstract fun trash(): TrashDao

    companion object {
        const val FILE_NAME = "cliptiffin.db"

        fun open(context: Context, name: String = FILE_NAME): ClipTiffinDatabase =
            Room.databaseBuilder(context.applicationContext, ClipTiffinDatabase::class.java, name)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .build()
    }
}
