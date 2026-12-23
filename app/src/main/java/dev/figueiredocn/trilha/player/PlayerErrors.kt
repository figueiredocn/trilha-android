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

/** Tipo de falha, que decide o que o serviço faz sozinho. */
enum class FailKind {
    BOT,      // YouTube pediu "não sou um robô": espera, tenta de novo, depois pula
    CONTENT,  // vídeo com restrição (idade, país, privado, pago): pula na hora
    NETWORK,  // sem internet: pausa e retoma sozinho quando a conexão voltar
    EXPIRED,  // endereço do áudio expirou/foi recusado: pega outro e continua do mesmo ponto
    OTHER,    // desconhecido: tenta de novo uma vez, depois pula
}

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

    fun classify(t: Throwable): FailKind {
        var e: Throwable? = t
        while (e != null) {
            when (e) {
                is SignInConfirmNotBotException, is ReCaptchaException -> return FailKind.BOT
                is AgeRestrictedContentException, is GeographicRestrictionException, is PaidContentException,
                is YoutubeMusicPremiumContentException, is PrivateContentException,
                is ContentNotAvailableException -> return FailKind.CONTENT
                is UnknownHostException, is SocketTimeoutException, is java.net.ConnectException,
                is java.net.NoRouteToHostException -> return FailKind.NETWORK
                is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException ->
                    return if (e.responseCode in listOf(403, 404, 410, 416)) FailKind.EXPIRED else FailKind.OTHER
            }
            e = e.cause
        }
        if (t is androidx.media3.common.PlaybackException) {
            when (t.errorCode) {
                androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> return FailKind.NETWORK
                androidx.media3.common.PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> return FailKind.EXPIRED
            }
        }
        return FailKind.OTHER
    }

    /** Aviso para a tela (sem registrar erro). */
    fun notify(msg: String) { _last.value = msg }

    fun report(context: Context, what: String, t: Throwable) {
        _last.value = friendly(t)
        log(context, what, t)
    }

    /** Só grava no registro de erros, sem aviso na tela. */
    fun log(context: Context, what: String, t: Throwable) {
        val msg = friendly(t)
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
