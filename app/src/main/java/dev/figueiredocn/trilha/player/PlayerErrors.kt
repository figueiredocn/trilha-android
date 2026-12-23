package dev.figueiredocn.trilha.player

import android.content.Context
import android.os.Build
import dev.figueiredocn.trilha.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException
import org.schabi.newpipe.extractor.exceptions.PaidContentException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException
import org.schabi.newpipe.extractor.exceptions.YoutubeMusicPremiumContentException
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.OffsetDateTime

/** Erro do YouTube já traduzido para o usuário (vai dentro da exceção que o player recebe). */
class TrilhaPlaybackException(val friendly: String, cause: Throwable) : IOException(friendly, cause)

/** Traduz erros de reprodução e guarda um registro em files/erros.log para diagnóstico. */
object PlayerErrors {
    private val _last = MutableStateFlow<String?>(null)
    val last: StateFlow<String?> = _last

    fun friendly(t: Throwable): String {
        var e: Throwable? = t
        while (e != null) {
            when (e) {
                is TrilhaPlaybackException -> return e.friendly
                is SignInConfirmNotBotException, is ReCaptchaException ->
                    return "O YouTube pediu para confirmar que você não é um robô. Tente de novo em alguns minutos ou troque entre Wi-Fi e dados móveis."
                is AgeRestrictedContentException -> return "Este vídeo tem restrição de idade e só toca com login no YouTube."
                is GeographicRestrictionException -> return "Este vídeo não está disponível no Brasil."
                is PaidContentException, is YoutubeMusicPremiumContentException -> return "Este conteúdo é pago (YouTube Premium) e não pode ser tocado."
                is PrivateContentException -> return "Este vídeo é privado."
                is ContentNotAvailableException -> return "Vídeo indisponível no YouTube" + (e.message?.let { ": $it" } ?: ".")
                is UnknownHostException -> return "Sem conexão com a internet."
                is SocketTimeoutException -> return "A internet está lenta demais: o YouTube não respondeu a tempo."
            }
            e = e.cause
        }
        return "Não foi possível tocar esta música (${t.javaClass.simpleName})."
    }

    fun report(context: Context, what: String, t: Throwable) {
        val msg = friendly(t)
        _last.value = msg
        runCatching {
            val f = File(context.filesDir, "erros.log")
            if (f.length() > 200_000) f.writeText("")
            f.appendText(buildString {
                appendLine("[${OffsetDateTime.now()}] app ${BuildConfig.VERSION_NAME} · ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}")
                appendLine("$what → $msg")
                appendLine(t.stackTraceToString().lines().take(40).joinToString("\n"))
                appendLine()
            })
        }
    }

    fun consume() { _last.value = null }

    fun logFile(context: Context) = File(context.filesDir, "erros.log")
}
