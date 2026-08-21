package dev.iscle.thetowers.game

import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.model.GameTeam
import dev.iscle.thetowers.platform.ItemAdapter
import dev.iscle.thetowers.platform.PlayerAdapter
import org.bukkit.ChatColor
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

/**
 * Everything a player is handed when they spawn.
 *
 * Team armour is marked with a lore line rather than persistent item data:
 * the persistent-data API only exists from 1.14, and a lore marker works
 * identically on every supported version - and doubles as a hint to the
 * player about why they cannot wear the other team's gear.
 */
class LoadoutService(
    private val config: TowersConfig,
    private val items: ItemAdapter,
    private val players: PlayerAdapter,
) {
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

    fun applyObserver(player: Player, others: Collection<Player>) {
        players.applySpectator(player, others)
    }

    fun ruleBook(): ItemStack = items.writtenBook("The Towers", "Quijx", ruleBookPages)

    /**
     * The four pieces from the map's respawn-room chests, reproduced exactly:
     * dyed in the team colour, ordinary breakable leather, and Projectile
     * Protection II on the leggings only.
     */
    private fun equipTeamArmor(player: Player, team: GameTeam) {
        val inventory = player.inventory
        inventory.helmet = teamPiece(Material.LEATHER_HELMET, team, "Helmet")
        inventory.chestplate = teamPiece(Material.LEATHER_CHESTPLATE, team, "Tunic")
        inventory.leggings = items.addProjectileProtection(
            teamPiece(Material.LEATHER_LEGGINGS, team, "Trousers"),
            LEGGING_PROJECTILE_PROTECTION,
        )
        inventory.boots = teamPiece(Material.LEATHER_BOOTS, team, "Boots")
    }

    private fun teamPiece(material: Material, team: GameTeam, piece: String): ItemStack {
        val name = "${team.chatColor}${team.displayName} ${ChatColor.GRAY}$piece"
        val stack = items.dyedLeather(material, team.armorColor, name)
        return items.addLore(stack, teamMarker(team))
    }

    /** The team an item belongs to, or `null` if it is not team gear. */
    fun teamOf(item: ItemStack?): GameTeam? {
        if (item == null) return null
        val lore = items.lore(item)
        if (lore.isEmpty()) return null
        for (team in GameTeam.entries) {
            if (lore.contains(teamMarker(team))) return team
        }
        return null
    }

    private fun teamMarker(team: GameTeam): String = "${ChatColor.DARK_GRAY}${team.displayName} team gear"

    private companion object {
        /** As found on the leggings in the map's respawn-room chests. */
        const val LEGGING_PROJECTILE_PROTECTION = 2
    }
}
