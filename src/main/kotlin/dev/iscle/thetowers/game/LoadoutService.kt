package dev.iscle.thetowers.game

import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.model.GameTeam
import dev.iscle.thetowers.util.Items
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import org.bukkit.NamespacedKey

/**
 * Everything a player is handed when they spawn.
 *
 * Team armour is tagged with a persistent-data key so the protection listener
 * can enforce the map's "don't wear the other team's armour" rule without
 * guessing from the dye colour.
 */
@SingleIn(AppScope::class)
@Inject
class LoadoutService(
    private val config: TowersConfig,
    plugin: Plugin,
) {
    private val teamKey = NamespacedKey(plugin, "team")

    private val ruleBookPages = listOf(
        "§lThe Towers§r\n\nA remake of the classic 2013 map by Quijx, now driven by a plugin.",
        "§lGoal§r\n\nScore ${config.match.targetPoints} points by jumping into the opponent's scorebox. " +
            "The scorebox sits directly above the other team's spawn.",
        "§lThe middle§r\n\nThree towers stand in the centre. One holds a beacon, one spawns " +
            "XP bottles and one spawns iron. Chests around the platforms hold different loot.",
        "§lRules§r\n\nThe plugin enforces these for you:\n\n- No building inside either tower.\n" +
            "- Supply chests cannot be broken.\n- No building near the observer deck.\n" +
            "- You cannot wear the other team's armour.",
        "§lCredits§r\n\nMap by Quijx.\nThanks to nocxx, Felix757575, louisxp3, SethBling and " +
            "everyone who playtested the original.",
    )

    /** Lobby kit: adventure mode, food and the rule book. */
    fun applyLobby(player: Player) {
        player.gameMode = GameMode.ADVENTURE
        if (config.lobby.foodAmount > 0) {
            player.inventory.addItem(ItemStack(config.lobby.foodItem, config.lobby.foodAmount))
        }
        if (config.lobby.giveRuleBook) player.inventory.setItem(8, ruleBook())
    }

    /** Combat kit handed out on every (re)spawn into a tower. */
    fun applyCombat(player: Player, team: GameTeam) {
        player.gameMode = GameMode.SURVIVAL
        if (config.respawn.foodAmount > 0) {
            player.inventory.addItem(ItemStack(config.respawn.foodItem, config.respawn.foodAmount))
        }
        if (config.respawn.teamArmor) equipTeamArmor(player, team)
    }

    fun applyObserver(player: Player) {
        player.gameMode = GameMode.SPECTATOR
    }

    fun ruleBook(): ItemStack = Items.book("The Towers", "Quijx", ruleBookPages)

    private fun equipTeamArmor(player: Player, team: GameTeam) {
        val label = Component.text("${team.displayName} ", team.textColor)
        val inventory = player.inventory
        inventory.helmet = teamPiece(Material.LEATHER_HELMET, team, label.append(Component.text("Helmet", NamedTextColor.GRAY)))
        inventory.chestplate = teamPiece(Material.LEATHER_CHESTPLATE, team, label.append(Component.text("Tunic", NamedTextColor.GRAY)))
        inventory.leggings = teamPiece(Material.LEATHER_LEGGINGS, team, label.append(Component.text("Trousers", NamedTextColor.GRAY)))
        inventory.boots = teamPiece(Material.LEATHER_BOOTS, team, label.append(Component.text("Boots", NamedTextColor.GRAY)))
    }

    private fun teamPiece(material: Material, team: GameTeam, name: Component): ItemStack =
        with(Items) {
            Items.dyedLeather(material, team.armorColor, name).withMeta { meta ->
                meta.persistentDataContainer.set(teamKey, PersistentDataType.STRING, team.id)
            }
        }

    /** The team an item belongs to, or `null` if it is not team gear. */
    fun teamOf(item: ItemStack?): GameTeam? {
        val meta = item?.itemMeta ?: return null
        val id = meta.persistentDataContainer.get(teamKey, PersistentDataType.STRING) ?: return null
        return GameTeam.byId(id)
    }
}
