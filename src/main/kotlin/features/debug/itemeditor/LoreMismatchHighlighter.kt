package moe.nea.firmament.features.debug.itemeditor
import java.util.WeakHashMap
import kotlinx.serialization.serializer
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import moe.nea.firmament.Firmament
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.HandledScreenKeyPressedEvent
import moe.nea.firmament.events.SlotRenderEvents
import moe.nea.firmament.features.debug.PowerUserTools
import moe.nea.firmament.repo.ItemCache
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.StringUtil.words
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.DataHolder
import moe.nea.firmament.util.extraAttributes
import moe.nea.firmament.util.focusedItemStack
import moe.nea.firmament.util.getLegacyFormatString
import moe.nea.firmament.util.mc.accessor
import moe.nea.firmament.util.mc.displayNameAccordingToNbt
import moe.nea.firmament.util.mc.loreAccordingToNbt
import moe.nea.firmament.util.render.drawGuiTexture
import moe.nea.firmament.util.skyBlockId
import moe.nea.firmament.util.skyblock.DungeonUtil
import moe.nea.firmament.util.skyblock.Rarity
import moe.nea.firmament.util.tr
import moe.nea.firmament.util.unformattedString
/**
 * Highlights items whose lore differs from the lore stored in the NEU repo.
 * Colours and formatting are compared too. Items with a `;` in their id, blacklisted items, modified items (enchantments,
 * gems, reforge, museum donation, ...), menu items (recognised by their lore) and differences that only concern `Requires` lines are ignored.
 * Nothing is highlighted inside dungeons, because dungeon items show different stats and lore.
 */
object LoreMismatchHighlighter {
	@Config
	object Blacklist : DataHolder<MutableSet<String>>(serializer(), "LoreMismatchBlacklist", ::mutableSetOf)
	private val cache = WeakHashMap<ItemStack, Boolean>()
	/**
	 * Lines that start like this only exist on menu items (bazaar, garden, composter, ...), which reuse a real item id
	 * but show completely different lore.
	 */
	private val menuLinePrefixes = listOf("click to ", "shift-click to ", "buy order setup")
	/** Text that only exists on menu items, wherever it appears in the name or lore. */
	private val menuTextMarkers = listOf(
		"buy price:",
		"sell price:",
		"avg. price",
		"bazaar price",
		"manage chips",
		"sowdust:",
		"fill your composter",
		"in your inventory:",
		"per unit",
		"in season",
		"out of season",
		"stored",
		"empty sack",
		"auction for item",
	)
	/**
	 * Real items end in a rarity line, and hints such as `Click to view recipe!` come after it. Menu items have no
	 * rarity line, so only the lines before the rarity line are checked and real items are never mistaken for menus.
	 */
	private fun isMenuItem(stack: ItemStack): Boolean {
		val accessor = stack.accessor()
		val all = (listOf(accessor.displayNameAccordingToNbt) + accessor.loreAccordingToNbt)
			.map { it.unformattedString.trim() }
		val lines = all.subList(0, loreEnd(all)).map { it.lowercase() }
		return lines.any { line ->
			menuLinePrefixes.any { line.startsWith(it) } || menuTextMarkers.any { line.contains(it) }
		}
	}
	/** Dark gray per-player totals such as `§8(+1,062)` at the end of stat lines. The exporter strips these too. */
	private val statSuffix = Regex("\\s*§8\\([+\\-]?[\\d,.]+%?\\)\\s*$")
	/** Custom data keys that mean the item was modified by the player, so its lore can't match the repo. */
	private val modifiedKeys = listOf(
		"enchantments", "gems", "modifier", "rarity_upgrades", "petInfo", "donated_museum",
		"upgrade_level", "talisman_enrichment",
	)
	private fun isModified(stack: ItemStack): Boolean {
		val attributes = stack.accessor().extraAttributes
		return modifiedKeys.any { attributes.contains(it) }
	}
	/** Index after the last line containing a rarity, or the line count if the lore has no rarity line. */
	private fun loreEnd(plain: List<String>): Int {
		val rarityIndex = plain.indexOfLast { line -> line.words().any { Rarity.fromString(it) != null } }
		return if (rarityIndex >= 0) rarityIndex + 1 else plain.size
	}
	/**
	 * Both sides are turned into components first and then exported with [getLegacyFormatString], the same way the
	 * exporter writes lore. That way colour and formatting differences count, while differences in how the codes were
	 * written (redundant resets, repeated codes) do not.
	 */
	private fun normalize(lines: List<Component>): List<String> {
		val plain = lines.map { it.unformattedString.trim() }
		// Everything after the rarity line is dynamic (recipe hints, owner info, ...) and is not exported either.
		val end = loreEnd(plain)
		return lines.subList(0, end).filterIndexed { index, _ ->
			plain[index].isNotEmpty() && !plain[index].contains("Requires")
		}.map { statSuffix.replace(it.getLegacyFormatString(trimmed = true), "").trim() }
	}
	private fun isMismatching(stack: ItemStack): Boolean {
		val sbId = stack.accessor().skyBlockId ?: return false
		val neuId = sbId.neuItem
		if (neuId.contains(";")) return false
		if (neuId in Blacklist.data) return false
		if (isMenuItem(stack)) return false
		if (isModified(stack)) return false
		val repoItem = RepoManager.getNEUItem(sbId) ?: return false
		val repoLore = normalize(repoItem.lore.map { ItemCache.un189Lore(it) })
		val itemLore = normalize(stack.accessor().loreAccordingToNbt)
		if (repoLore == itemLore) return false
		if (PowerUserTools.TConfig.debugLoreMismatch) {
			val index =
				(0 until maxOf(repoLore.size, itemLore.size)).first { repoLore.getOrNull(it) != itemLore.getOrNull(it) }
			Firmament.logger.info(
				"[lore-mismatch] $neuId line $index repo=${repoLore.getOrNull(index)} item=${
					itemLore.getOrNull(
						index
					)
				}"
			)
		}
		return true
	}
	@Subscribe
	fun onRender(event: SlotRenderEvents.Before) {
		if (!PowerUserTools.TConfig.highlightLoreMismatch) return
		if (DungeonUtil.isInDungeonIsland) return
		val stack = event.slot.item ?: return
		if (stack.isEmpty) return
		val mismatching = cache.getOrPut(stack) { isMismatching(stack) }
		if (!mismatching) return
		event.context.drawGuiTexture(
			Firmament.identifier("selected_pet_background"),
			event.slot.x, event.slot.y, 16, 16,
		)
	}
	@Subscribe
	fun onBlacklistKey(event: HandledScreenKeyPressedEvent) {
		if (!event.matches(PowerUserTools.TConfig.blacklistLoreMismatch)) return
		val stack = event.screen.focusedItemStack ?: return
		val sbId = stack.accessor().skyBlockId ?: return
		if (Blacklist.data.add(sbId.neuItem)) {
			Blacklist.markDirty()
			cache.clear()
			MC.sendChat(
				tr(
					"firmament.repo.lore-mismatch.blacklisted",
					"Added ${sbId.neuItem} to the lore mismatch blacklist."
				)
			)
		} else {
			MC.sendChat(
				tr(
					"firmament.repo.lore-mismatch.already",
					"${sbId.neuItem} is already on the lore mismatch blacklist."
				)
			)
		}
	}
}
