package com.example.scamcallmonitor.cloud

object AuthValidation {
    /** Only real Gmail accounts: Google Workspace / other domains are rejected. */
    fun isGmail(email: String): Boolean =
        Regex("^[a-z0-9](?:[a-z0-9.+_-]*[a-z0-9])?@(gmail|googlemail)\\.com$").matches(email.trim().lowercase())

    /** At least 8 characters with at least one letter and one digit. */
    fun isStrongPassword(pw: String): Boolean =
        pw.length >= 8 && pw.any { it.isLetter() } && pw.any { it.isDigit() }

    /** "+91" + 10 digits starting 6-9 (Indian mobile). Returns E.164 or null. */
    fun normalizeIndianMobile(input: String): String? {
        val digits = input.filter { it.isDigit() }.let { d ->
            when {
                d.length == 12 && d.startsWith("91") -> d.drop(2)
                d.length == 11 && d.startsWith("0") -> d.drop(1)
                else -> d
            }
        }
        return if (Regex("^[6-9]\\d{9}$").matches(digits)) "+91$digits" else null
    }

}
