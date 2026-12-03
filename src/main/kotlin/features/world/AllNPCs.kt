package moe.nea.firmament.features.world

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

object AllNPCs {
	val identifier: String get() = "all-npcs"

	var enabled: Boolean = false
		set(value) {
			field = value
			if (value) {
				updateCurrentIslandNpcs()
			}
		}

	var currentLocation: SkyBlockIsland? = null
	var currentIslandNpcs: List<NavigableWaypoint> = emptyList()

	fun updateCurrentIslandNpcs() {
		val island = currentLocation ?: SBData.skyblockLocation
		if (island == null) {
			currentIslandNpcs = emptyList()
			return
		}
		val all = runCatching {
			RepoManager.neuRepo.items.items.values
				.asSequence()
				.filter { !it.island.isNullOrBlank() }
				.map { NavigableWaypoint.NPCWaypoint(it) }
				.toList()
		}.getOrElse {
			NPCWaypoints.allNpcWaypoints
		}
		currentIslandNpcs = all.filter { it.island == island }
	}

	@Subscribe
	fun onRepoReloadRegistration(event: ReloadRegistrationEvent) {
		event.repo.registerReloadListener {
			updateCurrentIslandNpcs()
		}
	}

	@Subscribe
	fun onLocationChange(event: SkyblockServerUpdateEvent) {
		currentLocation = event.newLocraw?.skyblockLocation
		updateCurrentIslandNpcs()
	}

	@Subscribe
	fun onWorldRender(event: WorldRenderLastEvent) {
		if (!enabled) return
		if (currentIslandNpcs.isEmpty()) return
		renderInWorld(event) {
			currentIslandNpcs.forEach { npc ->
				waypoint(npc.position, Component.literal(npc.name))
			}
		}
	}

	@Subscribe
	fun onCommand(event: CommandEvent.SubCommand) {
		event.subcommand(DeveloperFeatures.DEVELOPER_SUBCOMMAND) {
			thenLiteral("allNpcs") {
				thenExecute {
					enabled = !enabled
					if (enabled) {
						source.sendFeedback(tr("firmament.dev.allnpcs.enabled", "All NPCs display enabled"))
					} else {
						source.sendFeedback(tr("firmament.dev.allnpcs.disabled", "All NPCs display disabled"))
					}
				}
				thenLiteral("on") {
					thenExecute {
						enabled = true
						source.sendFeedback(tr("firmament.dev.allnpcs.enabled", "All NPCs display enabled"))
					}
				}
				thenLiteral("off") {
					thenExecute {
						enabled = false
						source.sendFeedback(tr("firmament.dev.allnpcs.disabled", "All NPCs display disabled"))
					}
				}
				thenLiteral("toggle") {
					thenExecute {
						enabled = !enabled
						if (enabled) {
							source.sendFeedback(tr("firmament.dev.allnpcs.enabled", "All NPCs display enabled"))
						} else {
							source.sendFeedback(tr("firmament.dev.allnpcs.disabled", "All NPCs display disabled"))
						}
					}
				}
			}
		}
	}
}
