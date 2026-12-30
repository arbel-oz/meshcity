package com.citymesh.poc.ui

import com.citymesh.poc.contract.RunConfig
import com.citymesh.poc.contract.SecondaryPhy
import com.citymesh.poc.contract.TxPower

/**
 * Parses the parameters the computer sends over adb (SPEC §7.6): `key=value` pairs separated by
 * commas, with the SPEC names; anything left out keeps its default. Pure logic.
 */
object RunPlan {
    private const val DEFAULTS = "default"

    /** The config, or null if a name is unknown or a value is out of range. */
    fun parse(text: String): RunConfig? {
        var form = ConfigForm()
        if (text.trim() == DEFAULTS) return form.toConfigOrNull()
        for (part in text.split(',')) {
            val key = part.substringBefore('=').trim()
            val value = part.substringAfter('=', "").trim()
            form =
                when (key) {
                    "secondaryPhy" ->
                        form.copy(secondaryPhy = SecondaryPhy.entries.firstOrNull { it.label == value } ?: return null)
                    "txPower" -> form.copy(txPower = TxPower.entries.firstOrNull { it.name == value } ?: return null)
                    in ConfigForm.RANGES -> form.with(key, value)
                    else -> return null
                }
        }
        return form.toConfigOrNull()
    }
}
