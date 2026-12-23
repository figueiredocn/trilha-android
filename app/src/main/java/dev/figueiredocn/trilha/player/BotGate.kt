package dev.figueiredocn.trilha.player

/**
 * Quando o YouTube pede "não sou um robô", o bloqueio é da conexão inteira (não de uma música).
 * Insistir só prolonga o bloqueio, então o app todo (player e downloads) dá um tempo.
 */
object BotGate {
    @Volatile var until = 0L
        private set

    val active get() = System.currentTimeMillis() < until

    fun trip(minutes: Int) {
        until = maxOf(until, System.currentTimeMillis() + minutes * 60_000L)
    }

    fun clear() { until = 0L }
}
