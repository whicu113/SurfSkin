package com.monkee.iservplan.printing.core

import com.monkee.iservplan.printing.ipp.IppQueryOutcome
import com.monkee.iservplan.printing.security.PinChallenge

/**
 * Pure display helpers for the print preparation UI and confirmation dialog.
 * Keeps raw diagnostic values out of ordinary user-facing text.
 */
object PrintConfirmationFormatter {

    fun pagesLabel(pageCount: Int?): String = when (pageCount) {
        null -> "Nicht ermittelbar"
        1 -> "1 Seite"
        else -> "$pageCount Seiten"
    }

    fun costLabel(costText: String): String {
        val trimmed = costText.trim()
        return if (trimmed.isBlank() || trimmed == PrintJob.COST_UNKNOWN_LABEL) {
            "IServ zeigt keine Kosten an"
        } else {
            trimmed
        }
    }

    /**
     * Returns a short certificate status for the confirmation dialog when an IPP target was used.
     * Never describes an unconfirmed or changed certificate as trusted.
     */
    fun certificateStatus(manualIppUri: String, outcome: IppQueryOutcome?): String? {
        if (manualIppUri.isBlank() && outcome == null) return null
        val challenge = outcome?.pinChallenge
        return when {
            challenge is PinChallenge.ConfirmationRequired -> "Unbekannt – noch nicht bestätigt"
            challenge is PinChallenge.Mismatch -> "Geändert – nicht bestätigt"
            outcome == null -> "Noch nicht geprüft"
            outcome.isSuccess && outcome.encrypted -> "Verbindung geprüft"
            outcome.isSuccess && !outcome.encrypted -> "Nicht verwendet (unverschlüsselt)"
            else -> "Prüfung nicht abgeschlossen"
        }
    }
}
