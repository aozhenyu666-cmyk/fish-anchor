package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

// A request owns an immutable prefix. Later changes must never be sent as part of its retry.
data class WalletBatch(val seq: Int, val minutes: Int) {
    fun remainder(pending: Int, ack: Int): Int = if (seq == ack) pending - minutes else pending
    companion object {
        fun freeze(seq: Int, pending: Int) = WalletBatch(seq, pending.coerceIn(-180, 120))
    }
}
