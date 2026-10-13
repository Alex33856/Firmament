package moe.nea.firmament.features.debug.itemeditor
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import net.minecraft.network.chat.Component
import moe.nea.firmament.Firmament
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.HandledScreenKeyPressedEvent
import moe.nea.firmament.features.debug.PowerUserTools
import moe.nea.firmament.util.ClipboardUtils
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.focusedItemStack
import moe.nea.firmament.util.getLegacyFormatString
import moe.nea.firmament.util.mc.accessor
import moe.nea.firmament.util.mc.loreAccordingToNbt
import moe.nea.firmament.util.tr
object EnchantmentDataExporter {
	// Hypixel uses "Source:" when there is only one source, "Sources:" otherwise
	private val sourceHeadings = setOf("source:", "sources:")
	// Warning lines on ultimate enchants that should not end up in the repo
	private val ignoredLines = setOf(
		"you can only have 1 ultimate",
		"enchantment on an item!",
	)
	// Matches: optional whitespace, any number of §x codes, optional whitespace, "-", then the body
	private val bulletRegex = Regex("^\\s*(?:§[0-9a-fk-or]\\s*)*-\\s*(.*)$", RegexOption.IGNORE_CASE)
	/** Canonical bullet: " §7- <body>" (leading space, body keeps its own colors). */
	fun normalizeBullet(line: String): String {
		val body = bulletRegex.matchEntire(line)?.groupValues?.get(1) ?: return line
		return " §7- $body"
	}
	fun isEnchantmentGuideTitle(title: String): Boolean = title.contains("Enchantment Guide", ignoreCase = true)
	fun createRepoLoreSnippet(lore: List<Component>): String? {
		val startIndex = lore.indexOfFirst { it.string.trim().lowercase() in sourceHeadings }
		if (startIndex < 0) return null
		val lines = lore.drop(startIndex)
			.filterNot { it.string.trim().lowercase() in ignoredLines }
			.map { normalizeBullet(it.getLegacyFormatString(trimmed = true)) }
		// Removing the warning leaves two blank lines in a row, so collapse them
		val collapsed = buildList<String> {
			for (line in lines) {
				if (line.isBlank() && lastOrNull()?.isBlank() == true) continue
				add(line)
			}
		}
		val trimmedLore = collapsed.dropLastWhile { it.isBlank() }.map { JsonPrimitive(it) }
		val jsonLore = Firmament.twoSpaceJson.encodeToString(JsonArray(trimmedLore))
		return jsonLore.removeSurrounding("[\n", "\n]").trim() + ","
	}
	@Subscribe
	fun onKeyPress(event: HandledScreenKeyPressedEvent) {
		if (!event.matches(PowerUserTools.TConfig.exportEnchantmentData)) return
		if (!isEnchantmentGuideTitle(event.screen.title.string)) return
		val item = event.screen.focusedItemStack
		if (item == null) {
			MC.sendChat(tr("firmament.repo.export.enchantment.no-item", "No item under the cursor."))
			return
		}
		val snippet = createRepoLoreSnippet(item.accessor().loreAccordingToNbt)
		if (snippet == null) {
			MC.sendChat(
				tr(
					"firmament.repo.export.enchantment.no-sources",
					"This item's lore does not contain a Source: or Sources: section."
				)
			)
			return
		}
		ClipboardUtils.setTextContent(snippet)
		MC.sendChat(
			tr(
				"firmament.repo.export.enchantment.success",
				"Copied the enchantment lore field to the clipboard."
			)
		)
	}
}
