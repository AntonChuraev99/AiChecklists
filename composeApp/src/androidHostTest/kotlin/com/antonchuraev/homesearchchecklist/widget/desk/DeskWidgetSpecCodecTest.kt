package com.antonchuraev.homesearchchecklist.widget.desk

import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskExportSpec
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The recipe a launcher widget carries in its own Glance state (FEATURE_SPEC §10) must come back
 * exactly as written — every kind, size and binding shape — and anything unreadable must be `null`,
 * never a half-decoded spec bound to the wrong list.
 */
class DeskWidgetSpecCodecTest {

    private val bindings = listOf(
        DeskTileBinding.None,
        DeskTileBinding.Checklist(checklistId = 42L),
        DeskTileBinding.Checklist(checklistId = 42L, fillId = 7L),
        DeskTileBinding.PendingChecklist(checklistCloudId = "cl0ud-ID_1"),
        DeskTileBinding.PendingChecklist(checklistCloudId = "a|b c/ü", fillCloudId = "fill|x"),
        DeskTileBinding.Example(templateId = "groceries|weekly"),
    )

    @Test
    fun everyKindSizeAndBindingRoundTrips() {
        DeskTileKind.entries.forEach { kind ->
            DeskTileSize.entries.forEach { size ->
                bindings.forEach { binding ->
                    listOf(null, 0L, 123_456_789_012L).forEach { source ->
                        val spec = DeskExportSpec(kind, size, binding, source)
                        assertEquals(spec, DeskWidgetSpecCodec.decode(DeskWidgetSpecCodec.encode(spec)), "$spec")
                    }
                }
            }
        }
    }

    @Test
    fun separatorInsideFreeTextDoesNotShiftColumns() {
        val spec = DeskExportSpec(
            DeskTileKind.Checklist,
            DeskTileSize.Large,
            DeskTileBinding.PendingChecklist("x|y|z", "1|2"),
            sourceTileId = 9L,
        )
        val encoded = DeskWidgetSpecCodec.encode(spec)
        assertEquals(7, encoded.split("|").size, encoded)
        assertEquals(spec, DeskWidgetSpecCodec.decode(encoded))
    }

    @Test
    fun unreadableInputIsNull() {
        val valid = DeskWidgetSpecCodec.encode(
            DeskExportSpec(DeskTileKind.Progress, DeskTileSize.Small, DeskTileBinding.Checklist(3L), 1L),
        )
        listOf(
            null,
            "",
            "   ",
            "garbage",
            valid.replaceFirst("v1", "v2"),                 // unknown version
            valid.replace("Progress", "Renamed"),           // enum constant renamed since the write
            valid.replace("Small", "Huge"),
            valid.replace("|list|", "|folder|"),            // unknown binding type
            valid.replace("|3|", "|three|"),                // non-numeric list id
            valid.substringBeforeLast("|"),                 // truncated
            "$valid|extra",                                 // extra column
            "v1|Checklist|Square|pending||||",              // pending without a cloud id
            "v1|Checklist|Square|example||||",              // example without a template id
            "v1|Checklist|Square|list|5|x|",                // non-numeric fill id
            "v1|Checklist|Square|none|||abc",               // non-numeric source tile
        ).forEach { raw -> assertNull(DeskWidgetSpecCodec.decode(raw), "should not decode: $raw") }
    }
}
