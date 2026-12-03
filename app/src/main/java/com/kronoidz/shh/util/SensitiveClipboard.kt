package com.kronoidz.shh.util

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle

object SensitiveClipboard {
    private const val EXTRA_IS_SENSITIVE_COMPAT = "android.content.extra.IS_SENSITIVE"

    fun copy(context: Context, label: String, secretText: String, sensitive: Boolean = true) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, secretText)
        if (sensitive) {
            val extras =
                    PersistableBundle().apply {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                        } else {
                            putBoolean(EXTRA_IS_SENSITIVE_COMPAT, true)
                        }
                    }
            clip.description.extras = extras
        }
        clipboard.setPrimaryClip(clip)
    }
}
