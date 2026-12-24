package dev.glowcow.stackd.pkpass

import android.content.Context
import android.net.Uri
import dev.glowcow.stackd.data.Card
import dev.glowcow.stackd.data.CardColors
import dev.glowcow.stackd.data.CardKind
import dev.glowcow.stackd.data.CardRepository
import dev.glowcow.stackd.data.CardSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

class PassImporter(private val context: Context, private val repo: CardRepository) {

    /**
     * Imports every pass in the file and returns their card ids. Re-importing a pass updates it in place; one that
     * cannot be read does not keep the others of a bundle out.
     */
    suspend fun import(uri: Uri): List<String> = withContext(Dispatchers.IO) {
        val passes = context.contentResolver.openInputStream(uri)?.use { PkPassParser().passes(it) }
            ?: throw PkPassException("Cannot open the file")
        val ids = ArrayList<String>()
        var failure: Exception? = null
        for (read in passes) {
            val pass = try {
                read()
            } catch (error: PkPassException) {
                failure = failure ?: error
                continue
            }
            ids += store(pass)
        }
        if (ids.isEmpty()) failure?.let { throw it }
        ids
    }

    /** Replaces [card] with a copy fetched from its issuer; fails if the archive holds another pass. */
    suspend fun replace(card: Card, archive: ByteArray, lastModified: String?): Card {
        val pass = withContext(Dispatchers.IO) { PkPassParser().parse(archive.inputStream()) }
            .firstOrNull { it.passTypeId == card.passTypeId && it.serial == card.serial }
            ?: throw PkPassException("The issuer returned a different pass")
        val now = System.currentTimeMillis()
        return update(card.id, pass) { it.copy(lastModified = lastModified, updatedAt = now) } ?: throw PkPassException("The card is gone")
    }

    /** Fills in what passes imported before it was stored lack: the update service and the barcode's character set. */
    suspend fun backfill() {
        for (card in repo.cards.first()) {
            if (!card.isPass) continue
            val pass = stored(card) ?: continue
            repo.edit(card.id) {
                it.copy(
                    webServiceUrl = it.webServiceUrl ?: pass.webServiceUrl,
                    authToken = it.authToken ?: pass.authToken,
                    barcodeEncoding = pass.barcode?.encoding,
                )
            }
        }
    }

    /** The pass as its archive here has it. */
    private suspend fun stored(card: Card): ParsedPass? = withContext(Dispatchers.IO) {
        runCatching { repo.passArchive(card.id).inputStream().use { PkPassParser().parse(it) } }.getOrNull()
    }?.firstOrNull { it.passTypeId == card.passTypeId && it.serial == card.serial }

    private suspend fun store(pass: ParsedPass): String {
        val existing = repo.findPass(pass.passTypeId, pass.serial)
        if (existing != null && update(existing.id, pass) { it.copy(lastModified = null, updatedAt = null) } != null) return existing.id
        val id = CardRepository.newId()
        writeFiles(id, pass)
        repo.save(card(id, pass))
        return id
    }

    /** Puts [pass] in place of the one a card holds, keeping what the user changed on it; null when the card is gone. */
    private suspend fun update(id: String, pass: ParsedPass, finish: (Card) -> Card): Card? {
        val before = repo.get(id)?.let { stored(it) }?.let { card(id, it) }
        val fresh = card(id, pass)
        if (repo.get(id) == null) return null
        writeFiles(id, pass)
        val updated = repo.edit(id) { now ->
            val recoloured = before != null && now.bgColor != before.bgColor
            finish(
                fresh.copy(
                    kind = if (before != null && now.kind != before.kind) now.kind else fresh.kind,
                    name = if (before != null && now.name != before.name) now.name else fresh.name,
                    subtitle = if (before != null && now.subtitle != before.subtitle) now.subtitle else fresh.subtitle,
                    bgColor = if (recoloured) now.bgColor else fresh.bgColor,
                    fgColor = if (recoloured) now.fgColor else fresh.fgColor,
                    labelColor = if (recoloured) now.labelColor else fresh.labelColor,
                    note = now.note,
                    pinned = now.pinned,
                    createdAt = now.createdAt,
                    lastUsedAt = now.lastUsedAt,
                ),
            )
        }
        // Deleted while its files were being written.
        if (updated == null) withContext(Dispatchers.IO) { repo.passDir(id).deleteRecursively() }
        return updated
    }

    private suspend fun writeFiles(id: String, pass: ParsedPass) = repo.replacePass(id) { dir ->
        File(dir, repo.passArchive(id).name).writeBytes(pass.raw)
        pass.images.forEach { (role, bytes) -> File(dir, "$role.png").writeBytes(bytes) }
    }

    /** A new card as [pass] describes it. */
    private fun card(id: String, pass: ParsedPass): Card {
        val ground = pass.backgroundColor ?: CardColors.forName(pass.title)
        return Card(
            id = id,
            kind = if (pass.style.isTicket) CardKind.TICKET else CardKind.CARD,
            source = CardSource.PKPASS,
            name = pass.title.ifBlank { pass.passTypeId },
            subtitle = pass.organization ?: pass.description,
            barcodeValue = pass.barcode?.message,
            barcodeFormat = pass.barcode?.format,
            barcodeAltText = pass.barcode?.altText,
            barcodeEncoding = pass.barcode?.encoding,
            bgColor = ground,
            fgColor = pass.foregroundColor ?: CardColors.inkFor(ground),
            labelColor = pass.labelColor,
            createdAt = System.currentTimeMillis(),
            relevantAt = pass.relevantAt,
            expiresAt = pass.expiresAt,
            voided = pass.voided,
            passTypeId = pass.passTypeId,
            serial = pass.serial,
            fieldsJson = Card.encodeFields(pass.fields),
            webServiceUrl = pass.webServiceUrl,
            authToken = pass.authToken,
        )
    }
}
