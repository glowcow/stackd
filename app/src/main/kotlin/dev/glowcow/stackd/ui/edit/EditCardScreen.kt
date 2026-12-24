package dev.glowcow.stackd.ui.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.glowcow.stackd.R
import dev.glowcow.stackd.StackdApp
import dev.glowcow.stackd.barcode.BarcodeFormat
import dev.glowcow.stackd.data.Card
import dev.glowcow.stackd.data.CardColors
import dev.glowcow.stackd.data.CardKind
import dev.glowcow.stackd.data.CardRepository
import dev.glowcow.stackd.data.CardSource
import dev.glowcow.stackd.ui.EditRoute
import dev.glowcow.stackd.ui.components.CardFace
import dev.glowcow.stackd.ui.components.ChoiceSheet
import dev.glowcow.stackd.ui.components.DetailScreen
import dev.glowcow.stackd.ui.components.Group
import dev.glowcow.stackd.ui.components.GroupDivider
import dev.glowcow.stackd.ui.components.GroupField
import dev.glowcow.stackd.ui.components.GroupRow
import dev.glowcow.stackd.ui.components.PillButton
import dev.glowcow.stackd.ui.components.cardMeta
import dev.glowcow.stackd.ui.theme.StackdIcons
import dev.glowcow.stackd.ui.theme.StackdTheme
import kotlinx.coroutines.launch
import java.io.File

class EditCardViewModel(private val route: EditRoute, private val repo: CardRepository) : ViewModel() {
    var loaded by mutableStateOf(route.id == null)
        private set
    private var original: Card? = null

    var name by mutableStateOf("")
    var subtitle by mutableStateOf("")
    var kind by mutableStateOf(CardKind.CARD)
    var value by mutableStateOf(route.draft?.value.orEmpty())
    /** null = pick from the value. */
    var format by mutableStateOf(route.draft?.format)
    var color by mutableIntStateOf(CardColors.palette.random())
    var note by mutableStateOf("")

    val isPass get() = original?.isPass == true

    init {
        route.id?.let { id ->
            viewModelScope.launch {
                repo.get(id)?.let { card ->
                    original = card
                    name = card.name
                    subtitle = card.subtitle.orEmpty()
                    kind = card.kind
                    value = card.barcodeValue.orEmpty()
                    format = card.barcodeFormat
                    color = card.bgColor
                    note = card.note.orEmpty()
                }
                loaded = true
            }
        }
    }

    val effectiveFormat: BarcodeFormat? get() = value.trim().takeIf { it.isNotEmpty() }?.let { format ?: BarcodeFormat.guess(it) }

    val canSave get() = loaded && name.isNotBlank() && (value.isNotBlank() || route.draft?.coverPath != null || isPass)

    fun preview(): Card = original?.let(::edited) ?: created("preview")

    private fun created(id: String) = edited(
        Card(
            id = id,
            kind = kind,
            source = route.draft?.source ?: CardSource.MANUAL,
            name = "",
            bgColor = color,
            fgColor = CardColors.inkFor(color),
            createdAt = System.currentTimeMillis(),
            coverPath = route.draft?.coverPath,
        ),
    )

    /** [base] with what this page can change; a pass keeps the barcode and the kind its issuer gave it. */
    private fun edited(base: Card): Card {
        val number = value.trim().takeIf { it.isNotEmpty() }
        val recoloured = original?.let { it.bgColor != color } ?: true
        val card = base.copy(
            name = name.trim(),
            subtitle = subtitle.trim().takeIf { it.isNotEmpty() },
            bgColor = if (recoloured) color else base.bgColor,
            fgColor = if (recoloured) CardColors.inkFor(color) else base.fgColor,
            labelColor = if (recoloured) null else base.labelColor,
            note = note.trim().takeIf { it.isNotEmpty() },
        )
        if (base.isPass) return card
        return card.copy(
            kind = kind,
            barcodeValue = number,
            barcodeFormat = effectiveFormat,
            barcodeAltText = base.barcodeAltText?.takeIf { number == base.barcodeValue },
        )
    }

    private var saved = false

    fun save(onSaved: (String) -> Unit) = viewModelScope.launch {
        saved = true
        val card = route.id?.let { repo.edit(it, ::edited) } ?: created(CardRepository.newId()).also { repo.save(it) }
        onSaved(card.id)
    }

    /** The page is left for good: a photo taken for a card that was not saved goes with it. */
    override fun onCleared() {
        if (!saved) route.draft?.coverPath?.let { File(it).delete() }
    }
}

@Composable
fun EditCardScreen(
    route: EditRoute,
    onClose: () -> Unit,
    onSaved: (String) -> Unit,
    vm: EditCardViewModel = viewModel(key = route.toString()) {
        EditCardViewModel(route, (this[APPLICATION_KEY] as StackdApp).container.cards)
    },
) {
    val colors = StackdTheme.colors
    var picker by remember { mutableStateOf<Picker?>(null) }
    val auto = stringResource(R.string.edit_format_auto)
    val kinds = listOf(CardKind.CARD to stringResource(R.string.kind_card), CardKind.TICKET to stringResource(R.string.kind_ticket))

    DetailScreen(
        title = stringResource(if (route.id == null) R.string.edit_new_title else R.string.edit_title),
        leave = StackdIcons.Close,
        leaveLabel = stringResource(R.string.cancel),
        onLeave = onClose,
        actions = {
            PillButton(stringResource(R.string.save), enabled = vm.canSave) { vm.save(onSaved) }
            Spacer(Modifier.width(8.dp))
        },
    ) {
        if (!vm.loaded) return@DetailScreen
        val preview = vm.preview().let { if (it.name.isEmpty()) it.copy(name = stringResource(R.string.edit_name_placeholder)) else it }
        CardFace(preview, cardMeta(preview), expanded = true, logo = null, onClick = null)

        Group {
            GroupField(stringResource(R.string.edit_name), vm.name, { vm.name = it }, capitalize = true)
            GroupDivider()
            GroupField(
                stringResource(R.string.edit_subtitle),
                vm.subtitle,
                { vm.subtitle = it },
                placeholder = stringResource(R.string.edit_subtitle_hint),
                capitalize = true,
            )
        }
        if (!vm.isPass) {
            Group {
                GroupField(stringResource(R.string.edit_number), vm.value, { vm.value = it }, keyboard = KeyboardType.Ascii)
                GroupDivider()
                GroupRow(stringResource(R.string.edit_kind), value = kinds.first { it.first == vm.kind }.second, onClick = { picker = Picker.KIND })
                GroupDivider()
                GroupRow(
                    stringResource(R.string.edit_format),
                    value = when (val chosen = vm.format) {
                        null -> vm.effectiveFormat?.let { "$auto · ${it.label}" } ?: auto
                        else -> chosen.label
                    },
                    onClick = { picker = Picker.FORMAT },
                )
            }
        }
        Group {
            Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 12.dp, bottom = 6.dp)) {
                Text(stringResource(R.string.edit_color), color = colors.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 6.dp))
                FlowRow {
                    CardColors.palette.forEach { col ->
                        // The swatch is 36 dp, its touch target 48.
                        Box(Modifier.size(48.dp).clip(CircleShape).clickable { vm.color = col }, contentAlignment = Alignment.Center) {
                            Box(
                                Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(col))
                                    .border(if (col == vm.color) 3.dp else 1.dp, if (col == vm.color) colors.text else colors.line, CircleShape),
                            )
                        }
                    }
                }
            }
        }
        Group {
            GroupField(stringResource(R.string.info_note), vm.note, { vm.note = it }, singleLine = false)
        }
    }

    when (picker) {
        Picker.KIND -> ChoiceSheet(
            title = stringResource(R.string.edit_kind),
            options = kinds,
            selected = vm.kind,
            onSelect = { vm.kind = it },
            onDismiss = { picker = null },
        )
        Picker.FORMAT -> ChoiceSheet(
            title = stringResource(R.string.edit_format),
            options = listOf<Pair<BarcodeFormat?, String>>(null to auto) + BarcodeFormat.entries.map { it to it.label },
            selected = vm.format,
            onSelect = { vm.format = it },
            onDismiss = { picker = null },
        )
        null -> Unit
    }
}

private enum class Picker { KIND, FORMAT }
