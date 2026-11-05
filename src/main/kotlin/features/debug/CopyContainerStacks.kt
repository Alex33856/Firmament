package moe.nea.firmament.features.debug

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.core.component.DataComponents
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.NbtOps
import net.minecraft.world.entity.player.Inventory
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.HandledScreenKeyPressedEvent
import moe.nea.firmament.util.ClipboardUtils
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.mc.SNbtFormatter.Companion.toPrettyString
import moe.nea.firmament.util.tr

/**
 * Copies every item of the open container (not the player inventory) as ItemStack data.
 * Empty slots and menu filler (stacks with `hide_tooltip`) are skipped. Each entry gets a `Slot` tag.
 */
object CopyContainerStacks {
	@Subscribe
	fun onKeyPress(event: HandledScreenKeyPressedEvent) {
		if (!event.matches(PowerUserTools.TConfig.copyContainerStacks)) return
		val screen = event.screen as? AbstractContainerScreen<*> ?: return

		val registryOps = MC.currentOrDefaultRegistries.createSerializationContext(NbtOps.INSTANCE)
		val list = ListTag()
		for (slot in screen.menu.slots) {
			if (slot.container is Inventory) continue
			val stack = slot.item
			if (stack.isEmpty) continue
			if (stack.get(DataComponents.TOOLTIP_DISPLAY)?.hideTooltip() == true) continue
			val tag = net.minecraft.world.item.ItemStack.CODEC.encodeStart(registryOps, stack).orThrow
			if (tag !is CompoundTag) continue
			tag.putInt("Slot", slot.index)
			list.add(tag)
		}

		if (list.isEmpty()) {
			MC.sendChat(tr("firmament.power-user.container-stacks.empty", "No items to copy in this container."))
			return
		}
		ClipboardUtils.setTextContent(list.toPrettyString())
		MC.sendChat(tr("firmament.power-user.container-stacks.copied", "Copied the container item stacks to the clipboard."))
	}
}
