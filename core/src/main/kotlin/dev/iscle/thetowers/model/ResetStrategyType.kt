package dev.iscle.thetowers.model

/** How the plugin restores the map after a match. */
enum class ResetStrategyType {
    /**
     * Unload the world, copy the pristine region files back over the live
     * ones, reload. The result is byte-for-byte the original map, because
     * nothing is replayed - the pristine bytes are simply put back.
     */
    WORLD_SWAP,

    /**
     * Replay a journal of every block the match touched, in reverse. Zero
     * downtime, but only as complete as the events Bukkit fires.
     */
    ROLLBACK,

    /** [WORLD_SWAP] when a fallback world is available, [ROLLBACK] otherwise. */
    AUTO,
}
