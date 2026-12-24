package moe.nea.firmament.features.world

import io.github.moulberry.repo.constants.Islands
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.commands.thenExecute
import moe.nea.firmament.commands.thenLiteral
import moe.nea.firmament.events.CommandEvent
import moe.nea.firmament.events.ReloadRegistrationEvent
import moe.nea.firmament.events.SkyblockServerUpdateEvent
import moe.nea.firmament.events.WorldRenderLastEvent
import moe.nea.firmament.features.debug.DeveloperFeatures
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.util.SBData
import moe.nea.firmament.util.SkyBlockIsland
import moe.nea.firmament.util.render.RenderInWorldContext.Companion.renderInWorld
import moe.nea.firmament.util.tr

object AllTeleporters {
	val identifier: String get() = "all-teleporters"

	var enabled: Boolean = false
		set(value) {
			field = value
			if (value) {
				updateCurrentIslandTeleporters()
			}
		}

	var currentLocation: SkyBlockIsland? = null
	var currentIslandTeleporters: List<Islands.Teleporter> = emptyList()

	fun updateCurrentIslandTeleporters() {
		val island = currentLocation ?: SBData.skyblockLocation
		if (island == null) {
			currentIslandTeleporters = emptyList()
			return
		}
		currentIslandTeleporters = runCatching {
			RepoManager.neuRepo.constants.islands.teleporters
				.filter { it.from == island.locrawMode }
		}.getOrDefault(emptyList())
	}

	@Subscribe
	fun onRepoReloadRegistration(event: ReloadRegistrationEvent) {
		event.repo.registerReloadListener {
			updateCurrentIslandTeleporters()
		}
	}

	@Subscribe
	fun onLocationChange(event: SkyblockServerUpdateEvent) {
		currentLocation = event.newLocraw?.skyblockLocation
		updateCurrentIslandTeleporters()
	}

	@Subscribe
	fun onWorldRender(event: WorldRenderLastEvent) {
		if (!enabled) return
		if (currentIslandTeleporters.isEmpty()) return
		renderInWorld(event) {
			currentIslandTeleporters.forEach { teleporter ->
				val pos = BlockPos.containing(
					teleporter.x.toDouble(),
					teleporter.y.toDouble(),
					teleporter.z.toDouble(),
				)
				val destination = SkyBlockIsland.forMode(teleporter.to)
				val label = if (destination.userFriendlyName != destination.locrawMode) {
					"-> ${destination.userFriendlyName} (${destination.locrawMode})"
				} else {
					"-> ${destination.locrawMode}"
				}
				waypoint(pos, Component.literal(label))
			}
		}
	}

	@Subscribe
	fun onCommand(event: CommandEvent.SubCommand) {
		event.subcommand(DeveloperFeatures.DEVELOPER_SUBCOMMAND) {
			thenLiteral("allTeleporters") {
				thenExecute {
					enabled = !enabled
					if (enabled) {
						source.sendFeedback(
							tr("firmament.dev.allteleporters.enabled", "All Teleporters display enabled")
						)
					} else {
						source.sendFeedback(
							tr("firmament.dev.allteleporters.disabled", "All Teleporters display disabled")
						)
					}
				}
				thenLiteral("on") {
					thenExecute {
						enabled = true
						source.sendFeedback(
							tr("firmament.dev.allteleporters.enabled", "All Teleporters display enabled")
						)
					}
				}
				thenLiteral("off") {
					thenExecute {
						enabled = false
						source.sendFeedback(
							tr("firmament.dev.allteleporters.disabled", "All Teleporters display disabled")
						)
					}
				}
				thenLiteral("toggle") {
					thenExecute {
						enabled = !enabled
						if (enabled) {
							source.sendFeedback(
								tr("firmament.dev.allteleporters.enabled", "All Teleporters display enabled")
							)
						} else {
							source.sendFeedback(
								tr("firmament.dev.allteleporters.disabled", "All Teleporters display disabled")
							)
						}
					}
				}
			}
		}
	}
}
