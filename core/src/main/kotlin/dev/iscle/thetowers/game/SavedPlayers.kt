package dev.iscle.thetowers.game

import dev.iscle.thetowers.util.fullReset
import dev.iscle.thetowers.util.getItems
import dev.iscle.thetowers.util.setItems
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import org.bukkit.potion.PotionEffect
import java.io.File

/** Keeps what players had before they joined the game, and gives it back when they leave. */
class SavedPlayers(private val folder: File) {
    private fun file(player: Player) = File(folder, "${player.uniqueId}.yml")

    fun has(player: Player): Boolean = file(player).isFile

    /** Does nothing if there is a save already, since the player is then carrying game items. */
    fun save(player: Player) {
        if (has(player)) return
        val yaml = YamlConfiguration()
        player.location.let {
            yaml.set("location.world", it.world?.name)
            yaml.set("location.x", it.x)
            yaml.set("location.y", it.y)
            yaml.set("location.z", it.z)
            yaml.set("location.yaw", it.yaw.toDouble())
            yaml.set("location.pitch", it.pitch.toDouble())
        }
        yaml.createSection("items").setItems(player.inventory.contents)
        yaml.createSection("armor").setItems(player.inventory.armorContents)
        yaml.set("effects", player.activePotionEffects.toList())
        yaml.set("game-mode", player.gameMode.name)
        yaml.set("health", player.health)
        yaml.set("food", player.foodLevel)
        yaml.set("saturation", player.saturation.toDouble())
        yaml.set("level", player.level)
        yaml.set("exp", player.exp.toDouble())
        yaml.set("total-exp", player.totalExperience)

        // Write to a temporary file first so a crash can't leave half a save.
        val temporary = File(folder, "${player.uniqueId}.tmp")
        yaml.save(temporary)
        check(temporary.renameTo(file(player))) { "Could not save the inventory of ${player.name}" }
    }

    /** Where the player was before joining, if that world is still loaded. */
    fun origin(player: Player): Location? {
        val yaml = YamlConfiguration.loadConfiguration(file(player))
        val world = yaml.getString("location.world")?.let { Bukkit.getWorld(it) } ?: return null
        return Location(
            world,
            yaml.getDouble("location.x"),
            yaml.getDouble("location.y"),
            yaml.getDouble("location.z"),
            yaml.getDouble("location.yaw").toFloat(),
            yaml.getDouble("location.pitch").toFloat(),
        )
    }

    fun restore(player: Player) {
        if (!has(player)) return
        val yaml = YamlConfiguration.loadConfiguration(file(player))
        player.fullReset(GameMode.valueOf(yaml.getString("game-mode") ?: "SURVIVAL"))
        yaml.getConfigurationSection("items")?.let { player.inventory.contents = it.getItems() }
        yaml.getConfigurationSection("armor")?.let { player.inventory.setArmorContents(it.getItems()) }
        yaml.getList("effects")?.forEach { if (it is PotionEffect) player.addPotionEffect(it) }
        player.health = yaml.getDouble("health").coerceIn(1.0, player.maxHealth)
        player.foodLevel = yaml.getInt("food")
        player.saturation = yaml.getDouble("saturation").toFloat()
        player.level = yaml.getInt("level")
        player.exp = yaml.getDouble("exp").toFloat().coerceIn(0f, 1f)
        player.totalExperience = yaml.getInt("total-exp")
        player.updateInventory()

        // Write the player to disk before dropping the save, or a crash would lose both.
        player.saveData()
        file(player).delete()
    }
}
