package moe.nea.firmament.features.inventory.buttons

import me.shedaniel.math.Rectangle
import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer
import kotlin.time.Duration.Companion.seconds
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.gui.screens.inventory.InventoryScreen
import net.minecraft.network.chat.Component
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.HandledScreenClickEvent
import moe.nea.firmament.events.HandledScreenForegroundEvent
import moe.nea.firmament.events.HandledScreenPushREIEvent
import moe.nea.firmament.impl.v1.FirmamentAPIImpl
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.ScreenUtil
import moe.nea.firmament.util.TimeMark
import moe.nea.firmament.util.accessors.getProperRectangle
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.DataHolder
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.gold
import moe.nea.firmament.util.unformattedString

object InventoryButtons {

	@Config
	object TConfig : ManagedConfig("inventory-buttons-config", Category.INVENTORY) {
		val _openEditor by button("open-editor") {
			openEditor()
		}
		val hoverText by toggle("hover-text") { true }
		val onlyInv by toggle("only-inv") { false }
	}

	@Config
	object DConfig : DataHolder<Data>(serializer(), "inventory-buttons", ::Data)

	@Serializable
	data class Data(
		var buttons: MutableList<InventoryButton> = mutableListOf()
	)

	/** Titles of the Spirit Leap menu (Spirit Leap / Infinileap) and the Ghost's teleport menu in dungeons. */
	private val spiritLeapTitles = setOf("Spirit Leap", "Teleport to Player")

	/**
	 * Titles of the storage menus. Matched by title only (not by screen class), because storage overlays of other
	 * mods replace the screen with their own `AbstractContainerScreen` but keep the original title.
	 */
	private val storageTitle = Regex(
		"^(?:Storage|Rift Storage \\(\\d+/\\d+\\)|Farming Toolkit|Hunting Toolkit)$" +
			"|Ender Chest.*\\(\\d+/\\d+\\)" +
			"|Backpack.*\\(Slot #\\d+\\)"
	)

	/** Titles of the F7/M7 terminals (same titles Odin matches in `TerminalTypes`). */
	private val terminalTitle = Regex(
		"^(?:Correct all the panes!" +
			"|Change all to same color!" +
			"|Click in order!" +
			"|What starts with: '\\w'\\?" +
			"|Select all the [\\w ]+ items!" +
			"|Click the button on time!)$"
	)

	/**
	 * Menus in which the buttons would be in the way: Spirit Leap, the storage menus (overview, ender chest,
	 * backpacks, rift storage, toolkits) and the F7/M7 terminals.
	 */
	private fun isButtonFreeMenu(screen: AbstractContainerScreen<*>): Boolean {
		val title = screen.title.unformattedString
		if (title in spiritLeapTitles) return true
		if (terminalTitle.matches(title)) return true
		return storageTitle.containsMatchIn(title)
	}

	fun getValidButtons(screen: AbstractContainerScreen<*>): Sequence<InventoryButton> {
		if (TConfig.onlyInv && screen !is InventoryScreen) return emptySequence()
		if (isButtonFreeMenu(screen)) return emptySequence()
		if (FirmamentAPIImpl.extensions.any { it.shouldHideInventoryButtons(screen) }) {
			return emptySequence()
		}
		return DConfig.data.buttons.asSequence().filter(InventoryButton::isValid)
	}


	@Subscribe
	fun onRectangles(it: HandledScreenPushREIEvent) {
		val bounds = it.screen.getProperRectangle()
		for (button in getValidButtons(it.screen)) {
			val buttonBounds = button.getBounds(bounds)
			it.block(buttonBounds)
		}
	}

	@Subscribe
	fun onClickScreen(it: HandledScreenClickEvent) {
		val bounds = it.screen.getProperRectangle()
		for (button in getValidButtons(it.screen)) {
			val buttonBounds = button.getBounds(bounds)
			if (buttonBounds.contains(it.mouseX, it.mouseY)) {
				MC.sendCommand(button.command!! /* non null invariant covered by getValidButtons */)
				break
			}
		}
	}

	var lastHoveredComponent: InventoryButton? = null
	var lastMouseMove = TimeMark.farPast()

	@Subscribe
	fun onRenderForeground(it: HandledScreenForegroundEvent) {
		val bounds = it.screen.getProperRectangle()

		var hoveredComponent: InventoryButton? = null
		for (button in getValidButtons(it.screen)) {
			val buttonBounds = button.getBounds(bounds)
			it.context.pose().pushMatrix()
			it.context.pose().translate(buttonBounds.minX.toFloat(), buttonBounds.minY.toFloat())
			button.render(it.context)
			it.context.pose().popMatrix()

			if (buttonBounds.contains(it.mouseX, it.mouseY) && TConfig.hoverText && hoveredComponent == null) {
				hoveredComponent = button
				if (lastMouseMove.passedTime() > 0.6.seconds && lastHoveredComponent === button) {
					it.context.setComponentTooltipForNextFrame(
						MC.font,
						listOf(Component.literal(button.command ?: "").gold()),
						buttonBounds.minX - 15,
						buttonBounds.maxY + 20,
					)
				}
			}
		}
		if (hoveredComponent !== lastHoveredComponent)
			lastMouseMove = TimeMark.now()
		lastHoveredComponent = hoveredComponent
		lastRectangle = bounds
	}

	var lastRectangle: Rectangle? = null
	fun openEditor() {
		ScreenUtil.setScreenLater(
			InventoryButtonEditor(
				lastRectangle ?: Rectangle(
					MC.window.guiScaledWidth / 2 - 88,
					MC.window.guiScaledHeight / 2 - 83,
					176, 166,
				)
			)
		)
	}
}
