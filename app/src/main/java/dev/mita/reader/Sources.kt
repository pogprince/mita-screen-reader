package dev.mita.reader

internal const val PREFS = "reader"
internal const val ENABLED = "across_apps"
// Older builds saved the absolute engine rate under "speed". A saved 2 would
// otherwise become the new maximum on upgrade.
internal const val SPEED = "relative_speed"

internal val browsers = setOf("com.android.chrome", "com.sec.android.app.sbrowser",
    "org.mozilla.firefox", "com.chrome.beta", "com.microsoft.emmx", "com.brave.browser")

private val blockedPackages = setOf("android", "dev.mita.reader", "com.android.systemui",
    "com.android.settings", "com.android.permissioncontroller", "com.google.android.permissioncontroller",
    "com.samsung.android.honeyboard", "com.google.android.inputmethod.latin", "com.android.vending",
    "com.android.packageinstaller", "com.google.android.packageinstaller")

internal fun eligible(id: String, acrossApps: Boolean): Boolean =
    id == CHATGPT || (acrossApps && id.isNotBlank() && id !in blockedPackages)

internal fun masked(value: String): Boolean = Regex("""[•●*]{4,}""").containsMatchIn(value)
