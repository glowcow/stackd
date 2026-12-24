package dev.glowcow.stackd.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

class CardRepository(private val dao: CardDao, private val filesDir: File) {

    val cards: Flow<List<Card>> = dao.observeAll()

    fun observe(id: String): Flow<Card?> = dao.observe(id)

    suspend fun all(): List<Card> = dao.all()

    suspend fun get(id: String): Card? = dao.get(id)

    suspend fun findPass(passTypeId: String, serial: String): Card? = dao.findPass(passTypeId, serial)

    suspend fun save(card: Card) = dao.upsert(card)

    /** Changes the card as it is now, not a copy read earlier; null when it is gone. */
    suspend fun edit(id: String, change: (Card) -> Card): Card? = dao.edit(id, change)

    suspend fun markUsed(id: String) = dao.markUsed(id, System.currentTimeMillis())

    suspend fun markChecked(id: String) = dao.markChecked(id, System.currentTimeMillis())

    suspend fun setPinned(id: String, pinned: Boolean) = dao.setPinned(id, pinned)

    suspend fun delete(id: String) {
        val card = dao.get(id) ?: return
        dao.delete(id)
        withContext(Dispatchers.IO) {
            files.withLock { passDir(id).deleteRecursively() }
            card.coverPath?.let { File(it).delete() }
        }
    }

    /** Replaces the files of a pass with what [fill] writes; a failure leaves the old ones. */
    suspend fun replacePass(id: String, fill: (File) -> Unit) = withContext(Dispatchers.IO) {
        files.withLock {
            val dir = passDir(id)
            val fresh = File(dir.path + FRESH)
            val old = File(dir.path + OLD)
            try {
                fresh.deleteRecursively()
                if (!fresh.mkdirs()) throw IOException("cannot create ${fresh.name}")
                fill(fresh)
                old.deleteRecursively()
                if (dir.exists() && !dir.renameTo(old)) throw IOException("cannot replace the pass")
                if (!fresh.renameTo(dir)) {
                    old.renameTo(dir)
                    throw IOException("cannot replace the pass")
                }
                old.deleteRecursively()
            } finally {
                fresh.deleteRecursively()
            }
        }
    }

    /** Clears what an interrupted import or an abandoned photo left behind. */
    suspend fun tidy() = withContext(Dispatchers.IO) {
        files.withLock {
            File(filesDir, "passes").listFiles().orEmpty().forEach { dir ->
                if (dir.name.endsWith(OLD)) {
                    val current = File(dir.path.removeSuffix(OLD))
                    if (current.exists() || !dir.renameTo(current)) dir.deleteRecursively()
                } else if (dir.name.endsWith(FRESH)) {
                    dir.deleteRecursively()
                }
            }
        }
        val used = dao.all().mapNotNullTo(HashSet()) { it.coverPath }
        // A photo of the last day may belong to a card still being filled in.
        val before = System.currentTimeMillis() - DAY_MS
        File(filesDir, "covers").listFiles().orEmpty().forEach { if (it.path !in used && it.lastModified() < before) it.delete() }
    }

    private val files = Mutex()

    fun passDir(id: String) = File(filesDir, "passes/$id")

    fun passImage(id: String, role: String): File? = File(passDir(id), "$role.png").takeIf { it.isFile }

    fun passArchive(id: String) = File(passDir(id), "pass.pkpass")

    val filesRoot: File get() = filesDir

    fun newCoverFile(): File = File(filesDir, "covers/${UUID.randomUUID()}.jpg").also { it.parentFile?.mkdirs() }

    companion object {
        private const val FRESH = ".new"
        private const val OLD = ".old"
        private const val DAY_MS = 24 * 3_600_000L

        fun newId(): String = UUID.randomUUID().toString()
    }
}
