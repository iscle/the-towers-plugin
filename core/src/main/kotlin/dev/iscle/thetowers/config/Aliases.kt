package dev.iscle.thetowers.config

import org.bukkit.Material
import org.bukkit.potion.PotionEffectType

/** Finds materials and potion effects by their modern or legacy name. */
object Aliases {
    private val MATERIALS: Map<String, List<String>> = mapOf(
        "SPAWNER" to listOf("MOB_SPAWNER"),
        "MOB_SPAWNER" to listOf("SPAWNER"),
        "PISTON" to listOf("PISTON_BASE"),
        "PISTON_BASE" to listOf("PISTON"),
        "STICKY_PISTON" to listOf("PISTON_STICKY_BASE"),
        "PISTON_HEAD" to listOf("PISTON_EXTENSION"),
        "MOVING_PISTON" to listOf("PISTON_MOVING_PIECE"),
        "REPEATER" to listOf("DIODE_BLOCK_OFF", "DIODE"),
        "COMPARATOR" to listOf("REDSTONE_COMPARATOR_OFF", "REDSTONE_COMPARATOR"),
        "REDSTONE_WIRE" to listOf("REDSTONE"),
        "REDSTONE_TORCH" to listOf("REDSTONE_TORCH_ON"),
        "REDSTONE_WALL_TORCH" to listOf("REDSTONE_TORCH_ON"),
        "REDSTONE_LAMP" to listOf("REDSTONE_LAMP_OFF"),
        "EXPERIENCE_BOTTLE" to listOf("EXP_BOTTLE"),
        "COMMAND_BLOCK" to listOf("COMMAND"),
        "END_PORTAL_FRAME" to listOf("ENDER_PORTAL_FRAME"),
        "OAK_PLANKS" to listOf("WOOD"),
        "CRAFTING_TABLE" to listOf("WORKBENCH"),
        "COBWEB" to listOf("WEB"),
    )

    // Missing on some versions, so not worth a warning.
    private val OPTIONAL = setOf(
        "BARRIER",
        "STRUCTURE_BLOCK",
        "CHAIN_COMMAND_BLOCK",
        "REPEATING_COMMAND_BLOCK",
        "OBSERVER",
        "MOVING_PISTON",
        "PISTON_HEAD",
        "REDSTONE_WALL_TORCH",
    )

    fun isOptional(name: String): Boolean = name.uppercase() in OPTIONAL

    fun material(name: String): Material? {
        val key = name.trim().uppercase()
        Material.matchMaterial(key)?.let { return it }
        MATERIALS[key]?.forEach { alias ->
            Material.matchMaterial(alias)?.let { return it }
        }
        return null
    }

    private val POTIONS: Map<String, List<String>> = mapOf(
        "RESISTANCE" to listOf("DAMAGE_RESISTANCE"),
        "DAMAGE_RESISTANCE" to listOf("RESISTANCE"),
        "HASTE" to listOf("FAST_DIGGING"),
        "FAST_DIGGING" to listOf("HASTE"),
        "MINING_FATIGUE" to listOf("SLOW_DIGGING"),
        "STRENGTH" to listOf("INCREASE_DAMAGE"),
        "INCREASE_DAMAGE" to listOf("STRENGTH"),
        "SLOWNESS" to listOf("SLOW"),
        "JUMP_BOOST" to listOf("JUMP"),
        "INSTANT_HEALTH" to listOf("HEAL"),
        "INSTANT_DAMAGE" to listOf("HARM"),
        "NAUSEA" to listOf("CONFUSION"),
        "REGENERATION" to listOf("REGENERATION"),
    )

    @Suppress("DEPRECATION")
    fun potionEffect(name: String): PotionEffectType? {
        val key = name.trim().uppercase()
        PotionEffectType.getByName(key)?.let { return it }
        POTIONS[key]?.forEach { alias ->
            PotionEffectType.getByName(alias)?.let { return it }
        }
        return null
    }
}
