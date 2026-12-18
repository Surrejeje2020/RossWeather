package com.rossweather.ui.more

import com.rossweather.ui.common.Italian
import com.rossweather.update.UpdateError

/** Testi in italiano per gli errori di aggiornamento. */
object UpdateText {
    fun error(e: UpdateError): String = when (e) {
        UpdateError.NETWORK -> "Download interrotto o rete assente. Riprova: il download riparte da dove si era fermato."
        UpdateError.NO_SPACE -> "Spazio insufficiente sul telefono. Libera un po' di spazio e riprova."
        UpdateError.HASH -> "Il file scaricato non corrisponde all'hash pubblicato: è stato eliminato e non verrà installato."
        UpdateError.SIGNATURE -> "L'APK è firmato con una chiave diversa da quella dell'app installata: Android rifiuterebbe l'aggiornamento."
        UpdateError.INVALID -> "Le informazioni sulla nuova versione non sono valide."
        UpdateError.INSTALL -> "Installazione non riuscita."
        UpdateError.CANCELLED -> "Installazione annullata."
        UpdateError.UNSUPPORTED -> "La nuova versione non è compatibile con questo telefono."
    }

    /** 66 861 546 → "63,8 MB". */
    fun megabytes(bytes: Long): String = String.format(Italian, "%.1f MB", bytes / 1_048_576.0)
}
