package dev.iscle.thetowers.game

import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.model.GameTeam
import dev.iscle.thetowers.platform.ItemAdapter
import dev.iscle.thetowers.platform.PlayerAdapter
import dev.iscle.thetowers.ui.Messages
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

class LoadoutService(
    private val config: TowersConfig,
    private val messages: Messages,
    private val items: ItemAdapter,
    private val players: PlayerAdapter,
) {
    /** Team gear is recognised by its lore, so this can't change when the messages are reloaded. */
    private val teamMarkers = GameTeam.entries.associateWith {
        messages.raw("armor.marker", "team" to messages.plainTeamName(it))
    }

    fun applyLobby(player: Player) {
        player.gameMode = GameMode.ADVENTURE
        if (config.lobby.foodAmount > 0) {
            player.inventory.addItem(ItemStack(config.lobby.foodItem, config.lobby.foodAmount))
        }
        if (config.lobby.giveRuleBook) player.inventory.setItem(8, ruleBook())
    }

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

    fun ruleBook(): ItemStack = items.writtenBook(
        messages.raw("rule-book.title"),
        "Quijx",
        messages.list("rule-book.pages", "points" to config.match.targetPoints),
    )

    private fun equipTeamArmor(player: Player, team: GameTeam) {
        val inventory = player.inventory
        inventory.helmet = teamPiece(Material.LEATHER_HELMET, team, "helmet")
        inventory.chestplate = teamPiece(Material.LEATHER_CHESTPLATE, team, "chestplate")
        inventory.leggings = items.addProjectileProtection(
            teamPiece(Material.LEATHER_LEGGINGS, team, "leggings"),
            LEGGING_PROJECTILE_PROTECTION,
        )
        inventory.boots = teamPiece(Material.LEATHER_BOOTS, team, "boots")
    }

    private fun teamPiece(material: Material, team: GameTeam, piece: String): ItemStack {
        val name = messages.raw("armor.$piece", "team" to "${team.chatColor}${messages.plainTeamName(team)}")
        val stack = items.dyedLeather(material, team.armorColor, name)
        return items.addLore(stack, teamMarkers.getValue(team))
    }

    fun teamOf(item: ItemStack?): GameTeam? {
        val lore = items.lore(item)
        return GameTeam.entries.firstOrNull { teamMarkers[it] in lore }
    }

    private companion object {
        const val LEGGING_PROJECTILE_PROTECTION = 2
    }
}
