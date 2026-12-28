package com.example.scamcallmonitor.phone

/** Only these packages can be requested from UsageStatsManager. No substring or app-label matches. */
internal enum class AppKind { PAYMENT, SUPPORT, AUTHENTICATOR }

internal val watchedApps = mapOf(
    "com.google.android.apps.nbu.paisa.user" to AppKind.PAYMENT,
    "com.phonepe.app" to AppKind.PAYMENT,
    "net.one97.paytm" to AppKind.PAYMENT,
    "in.org.npci.upiapp" to AppKind.PAYMENT,
    "com.sbi.lotusintouch" to AppKind.PAYMENT,
    "com.csam.icici.bank.imobile" to AppKind.PAYMENT,
    "com.axis.mobile" to AppKind.PAYMENT,
    "com.anydesk.anydeskandroid" to AppKind.SUPPORT,
    "com.teamviewer.quicksupport.market" to AppKind.SUPPORT,
    "com.teamviewer.host.market" to AppKind.SUPPORT,
    "com.google.android.apps.authenticator2" to AppKind.AUTHENTICATOR,
    "com.azure.authenticator" to AppKind.AUTHENTICATOR
)

internal enum class AppRisk { PAYMENT, SUPPORT, AUTHENTICATOR, COMBINED }

internal data class AppWarning(val line: Long, val risk: AppRisk?)

/** One active, uninterrupted line. Only the categories survive each query, never app names or times. */
internal class SimRisk {
    private val seen = mutableSetOf<AppKind>()
    var latest: AppRisk? = null
        private set

    fun observe(opened: Set<AppKind>): AppRisk? {
        val fresh = opened - seen
        if (fresh.isEmpty()) return null
        seen.addAll(fresh)
        val risk = when {
            AppKind.SUPPORT in seen && seen.size > 1 -> AppRisk.COMBINED
            AppKind.SUPPORT in fresh -> AppRisk.SUPPORT
            AppKind.AUTHENTICATOR in fresh -> AppRisk.AUTHENTICATOR
            else -> AppRisk.PAYMENT
        }
        if (latest == risk) return null
        latest = risk
        return risk
    }
}

internal fun CallView.canCheckSim() = request == Request.NONE && !state.protectedCall && !state.participant &&
    state.phase in setOf(Phase.RINGING, Phase.ACTIVE)

/** Android timestamps usage in wall time. Stop if that clock moves relative to elapsed time. */
internal class CallWindow(private val start: Long, private val elapsed: Long) {
    fun since(now: Long, uptime: Long): Long? {
        if (now < start || kotlin.math.abs((now - start) - (uptime - elapsed)) > 1000) return null
        // Brief overlap handles delayed delivery. Never look back before connection.
        return maxOf(start, now - 4000)
    }
}
