package dev.figueiredocn.trilha.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Timer de sono. O serviço de música registra [onFire] (pausar) e [onEndOfTrack]
 * (pausar ao fim da música atual). [label] é o texto do botão no player ("23 min").
 */
object SleepTimer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private val _label = MutableStateFlow<String?>(null)
    val label: StateFlow<String?> = _label

    var onFire: (() -> Unit)? = null
    var onEndOfTrack: ((Boolean) -> Unit)? = null

    fun startMinutes(min: Int) {
        cancel()
        val end = System.currentTimeMillis() + min * 60_000L
        job = scope.launch {
            while (true) {
                val left = end - System.currentTimeMillis()
                if (left <= 0) break
                _label.value = "${(left + 59_999) / 60_000} min"
                delay(1_000)
            }
            _label.value = null
            onFire?.invoke()
        }
    }

    fun endOfTrack() {
        cancel()
        _label.value = "Fim da música"
        onEndOfTrack?.invoke(true)
    }

    /** Chamado pelo serviço quando pausou no fim da música. */
    fun firedAtEndOfTrack() { _label.value = null; onEndOfTrack?.invoke(false) }

    fun cancel() {
        job?.cancel(); job = null
        if (_label.value == "Fim da música") onEndOfTrack?.invoke(false)
        _label.value = null
    }
}
