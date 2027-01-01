package dev.iscle.thetowers.model

enum class ResetStrategyType {
    WORLD_SWAP,

    ROLLBACK,

    /** [WORLD_SWAP] when possible, otherwise [ROLLBACK]. */
    AUTO,
}
