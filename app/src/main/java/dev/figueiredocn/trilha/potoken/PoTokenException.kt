/*
 * Adaptado do NewPipe (https://github.com/TeamNewPipe/NewPipe), app/src/main/java/org/schabi/newpipe/util/potoken,
 * commit da0f329. Copyright (C) NewPipe contributors. Licenciado sob a GNU GPL v3, como o Trilha.
 * Gera o "poToken" (comprovante de navegador do YouTube/BotGuard) dentro de uma WebView local,
 * o que evita o bloqueio "Confirme que você não é um robô" ao pedir o áudio.
 */
package dev.figueiredocn.trilha.potoken

class PoTokenException(message: String) : Exception(message)

// to be thrown if the WebView provided by the system is broken
class BadWebViewException(message: String) : Exception(message)

fun buildExceptionForJsError(error: String): Exception {
    return if (error.contains("SyntaxError")) {
        BadWebViewException(error)
    } else {
        PoTokenException(error)
    }
}
