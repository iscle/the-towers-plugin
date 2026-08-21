package dev.iscle.thetowers.config

import org.bukkit.Material
import org.bukkit.potion.PotionEffectType

/**
 * Cross-version name lookup for materials and potion effects.
 *
 * The 1.13 flattening renamed most block and item constants, and 1.20.5
 * renamed the potion effects. One `config.yml` has to work on both sides of
 * those splits, so every name is tried against a small alias table before the
 * plugin gives up on it.
 *
 * Names are listed modern-first because that is what the shipped config uses;
 * on an old server the second spelling is the one that resolves.
 */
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

    /**
     * Materials that simply do not exist on one side of the split.
     *
     * Looking these up is not an error worth warning about - a 1.7.10 server
     * has no barrier block, and that is fine.
     */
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

    /** Resolves a material by its own name or any known alias. */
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

    /** Resolves a potion effect by its own name or any known alias. */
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
