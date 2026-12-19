package com.example.ai

import com.example.data.parser.IpPoolProvider
import kotlin.math.roundToInt

/**
 * Deterministic, adaptive on-device diagnostic & optimization engine.
 * Runs 100% offline with zero network calls and uses real telemetry gathered by
 * [NetworkLearningStore] to diagnose lag, failures, dead pools, and security gaps.
 */
object OfflineDoctorEngine {

    fun runDiagnostics(
        snapshot: AppDiagnosticsSnapshot,
        learning: NetworkLearningSummary
    ): DiagnosticReport {
        val issues = mutableListOf<DiagnosticIssue>()
        var score = 100

        if (!snapshot.vpnPermissionGranted) {
            score -= 22
            issues.add(
                DiagnosticIssue(
                    id = "offline_vpn_perm",
                    title = "مجوز VPN فعال نیست",
                    severity = DiagnosticSeverity.CRITICAL,
                    explanation = "برای ساخت تونل واقعی TUN و نمایش کلید سیستمی، مجوز VPN اندروید لازم است.",
                    action = AutoFixAction.REQUEST_VPN_PERMISSION
                )
            )
        }

        if (!snapshot.notificationPermissionGranted) {
            score -= 6
            issues.add(
                DiagnosticIssue(
                    id = "offline_notif_perm",
                    title = "مجوز اعلان غیرفعال است",
                    severity = DiagnosticSeverity.WARNING,
                    explanation = "بدون مجوز اعلان، وضعیت لحظه‌ای سرعت، پینگ و دکمه قطع در نوار اعلان نمایش داده نمی‌شود.",
                    action = AutoFixAction.REQUEST_NOTIFICATION_PERMISSION
                )
            )
        }

        if (snapshot.totalIps < 50) {
            score -= 18
            issues.add(
                DiagnosticIssue(
                    id = "offline_low_pool",
                    title = "تعداد IPهای عمومی کم است (${snapshot.totalIps})",
                    severity = DiagnosticSeverity.CRITICAL,
                    explanation = "موتور آفلاین پیشنهاد می‌دهد استخر را از رنج‌های عمومی تأییدشده CDN با حداقل ۲۰۰ IP تازه غنی کنید.",
                    action = AutoFixAction.IMPORT_AI_VERIFIED_IPS
                )
            )
        }

        if (snapshot.testedIps == 0 || snapshot.reachableIps == 0) {
            score -= 20
            issues.add(
                DiagnosticIssue(
                    id = "offline_untested",
                    title = "IP فعالی با پینگ واقعی پیدا نشده",
                    severity = DiagnosticSeverity.CRITICAL,
                    explanation = "تست هم‌زمان واقعی (generate_204) هنوز IP پاسخ‌گو ثبت نکرده است. با یک لمس سریع‌ترین IP را پیدا و متصل کنید.",
                    action = AutoFixAction.TEST_AND_CONNECT_FASTEST
                )
            )
        } else if (snapshot.avgPingMs > 280) {
            score -= 14
            issues.add(
                DiagnosticIssue(
                    id = "offline_high_lag",
                    title = "لگ و پینگ بالا شناسایی شد (${snapshot.avgPingMs}ms)",
                    severity = DiagnosticSeverity.WARNING,
                    explanation = "میانگین تأخیر فعلی بالاست. با آموزش مجدد روی رنج‌های برنده (${learning.bestProvider?.displayNameFa ?: "همه CDNها"}) و تست تازه، پینگ را کاهش دهید.",
                    action = AutoFixAction.RETRAIN_AND_OPTIMIZE
                )
            )
        }

        if (snapshot.deadIps > 0) {
            val penalty = (snapshot.deadIps / 10).coerceIn(4, 15)
            score -= penalty
            issues.add(
                DiagnosticIssue(
                    id = "offline_dead_ips",
                    title = "${snapshot.deadIps} IP مرده در پایگاه داده وجود دارد",
                    severity = DiagnosticSeverity.WARNING,
                    explanation = "حذف IPهای بدون پاسخ سرعت اسکن و انتخاب خودکار را بالا می‌برد و لگ لیست سرورها را کم می‌کند.",
                    action = AutoFixAction.CLEANUP_DEAD_DUPLICATES
                )
            )
        }

        if (!snapshot.fragmentEnabled) {
            score -= 10
            issues.add(
                DiagnosticIssue(
                    id = "offline_fragment_off",
                    title = "Fragment برای عبور از فیلترینگ خاموش است",
                    severity = DiagnosticSeverity.WARNING,
                    explanation = "در شبکه‌های دارای محدودیت TLS، فعال‌سازی Fragment (۱۰۰-۲۰۰) پایداری و سرعت برقراری اتصال را افزایش می‌دهد.",
                    action = AutoFixAction.ENABLE_FRAGMENT
                )
            )
        }

        if (!snapshot.killSwitch || !snapshot.autoFailover || !snapshot.blockIpv6Leak) {
            score -= 12
            issues.add(
                DiagnosticIssue(
                    id = "offline_security_off",
                    title = "محافظت قطع خودکار یا ضدنشت خاموش است",
                    severity = DiagnosticSeverity.WARNING,
                    explanation = "برای جلوگیری از نشت DNS/IPv6 و جایگزینی خودکار هنگام قطع شدن سرور، Kill Switch و Failover را فعال کنید.",
                    action = AutoFixAction.ENABLE_FAILOVER_AND_KILLSWITCH
                )
            )
        }

        if (snapshot.testConcurrency < 80 || snapshot.testTimeoutMs > 6000) {
            score -= 6
            issues.add(
                DiagnosticIssue(
                    id = "offline_concurrency",
                    title = "پارامترهای اسکن هم‌زمان بهینه نیستند",
                    severity = DiagnosticSeverity.INFO,
                    explanation = "تنظیم هم‌زمانی روی ۱۲۰ رشته و تایم‌اوت روی ۳۵۰۰ میلی‌ثانیه سرعت یافتن IP سالم را به‌طور چشم‌گیری بهبود می‌دهد.",
                    action = AutoFixAction.OPTIMIZE_CONCURRENCY_TIMEOUT
                )
            )
        }

        if (snapshot.preferredProtocol != "AUTO" && snapshot.reachableIps < 3) {
            score -= 8
            issues.add(
                DiagnosticIssue(
                    id = "offline_proto_lock",
                    title = "قفل پروتکل روی ${snapshot.preferredProtocol} محدودکننده است",
                    severity = DiagnosticSeverity.INFO,
                    explanation = "قرار دادن پروتکل روی حالت خودکار اجازه می‌دهد سریع‌ترین IP بین تمام پروتکل‌ها انتخاب شود.",
                    action = AutoFixAction.RESET_PROTOCOL_TO_AUTO
                )
            )
        }

        if (!snapshot.batteryOptimizationIgnored) {
            score -= 5
            issues.add(
                DiagnosticIssue(
                    id = "offline_battery",
                    title = "محدودیت باتری اندروید فعال است",
                    severity = DiagnosticSeverity.INFO,
                    explanation = "معافیت از بهینه‌سازی باتری از بسته شدن تونل VPN در پس‌زمینه جلوگیری می‌کند.",
                    action = AutoFixAction.REQUEST_BATTERY_EXEMPTION
                )
            )
        }

        if (!snapshot.isNativeCoreLoaded) {
            issues.add(
                DiagnosticIssue(
                    id = "offline_native_core",
                    title = "هسته بومی sing-box (libbox.aar) نصب نشده",
                    severity = DiagnosticSeverity.INFO,
                    explanation = "تونل TUN و تست واقعی فعال‌اند؛ برای عبور رمزگذاری‌شده کامل VLESS/Reality فایل libbox.aar را در مسیر app/libs/ قرار دهید.",
                    action = AutoFixAction.NONE
                )
            )
        }

        val finalScore = score.coerceIn(10, 100)
        val bestHint = learning.bestProvider?.let {
            " بهترین منبع آموخته‌شده روی شبکه شما: ${it.displayNameFa} (موفقیت ${it.successRatePercent}%، میانگین ${it.emaPingMs.roundToInt()}ms)."
        }.orEmpty()

        val summary = when {
            issues.none { it.action.isExecutableAutomatically } ->
                "تحلیل آفلاین تکمیل شد: تنظیمات کلیدی در وضعیت بهینه هستند.$bestHint"
            else ->
                "تحلیل آفلاین ${issues.count { it.action.isExecutableAutomatically }} مورد قابل اصلاح پیدا کرد (بر پایه ${learning.trainingSamples} نمونه آموزشی).$bestHint"
        }

        return DiagnosticReport(
            healthScore = finalScore,
            summary = summary,
            issues = issues,
            engineLabel = AiEngineModel.OFFLINE_SMART_ENGINE.displayNameFa,
            isOfflineReport = true
        )
    }

    fun discoverIps(learning: NetworkLearningSummary): AiIpDiscoveryResult {
        val ranked = learning.providerStats
            .filter { it.totalTests > 0 }
            .sortedByDescending { it.learnedScore }
            .mapNotNull { runCatching { IpPoolProvider.valueOf(it.providerName) }.getOrNull() }

        val selectedProviders = if (ranked.isNotEmpty()) {
            ranked.take(2)
        } else {
            listOf(IpPoolProvider.CLOUDFLARE, IpPoolProvider.FASTLY, IpPoolProvider.GCORE)
        }

        val cidrs = selectedProviders.flatMap { it.cidrs }.distinct()
        val names = selectedProviders.joinToString(" و ") { it.displayNameFa }
        val rationale = if (ranked.isNotEmpty()) {
            "انتخاب رنج‌های عمومی $names بر اساس بیشترین نرخ موفقیت واقعی در حافظه آموزشی اپ (${learning.trainingSamples} تست)."
        } else {
            "انتخاب رنج‌های عمومی و مستند $names برای شروع اولین دوره تست و آموزش واقعی شبکه."
        }

        return AiIpDiscoveryResult(
            engineLabel = AiEngineModel.OFFLINE_SMART_ENGINE.displayNameFa,
            cidrs = cidrs,
            port = 443,
            rationale = rationale
        )
    }

    fun answerQuestion(
        question: String,
        snapshot: AppDiagnosticsSnapshot,
        learning: NetworkLearningSummary
    ): String {
        val q = question.lowercase()
        val best = learning.bestProvider
        return buildString {
            appendLine("[پاسخ موتور آفلاین هوشمند]")
            when {
                "ip" in q || "آیپی" in q || "ایپی" in q || "دریافت" in q || "رنج" in q -> {
                    appendLine("• هم‌اکنون ${snapshot.totalIps} IP در استخر دارید (${snapshot.reachableIps} فعال و ${snapshot.deadIps} مرده).")
                    if (best != null) {
                        appendLine("• بهترین منبع یادگرفته‌شده برای اینترنت شما: ${best.displayNameFa} با نرخ موفقیت ${best.successRatePercent}% و میانگین ${best.emaPingMs.roundToInt()}ms.")
                    }
                    appendLine("• برای افزودن IPهای عمومی تازه، دکمه «دریافت و تست IP با AI» را بزنید تا تمام IPها از فیلتر ضد IP خصوصی/جعلی عبور کرده و تست واقعی شوند.")
                }
                "لگ" in q || "پینگ" in q || "کند" in q || "سرعت" in q || "lag" in q || "ping" in q -> {
                    appendLine("• وضعیت فعلی: میانگین پینگ ${if (snapshot.avgPingMs > 0) "${snapshot.avgPingMs}ms" else "تست‌نشده"}، بهترین پینگ ${if (snapshot.minPingMs > 0) "${snapshot.minPingMs}ms" else "—"}.")
                    appendLine("• پیشنهاد فوری: ۱) IPهای مرده (${snapshot.deadIps}) را پاک‌سازی کنید ۲) Fragment را روی 100-200 فعال نگه دارید ۳) هم‌زمانی تست را روی 120 و تایم‌اوت را روی 3500ms بگذارید ۴) «اسکن و اتصال به سریع‌ترین IP» را اجرا کنید.")
                }
                "dns" in q || "نشت" in q || "kill" in q || "امنیت" in q -> {
                    appendLine("• DNS فعلی: ${snapshot.dnsProvider} | Kill Switch: ${if (snapshot.killSwitch) "فعال" else "خاموش"} | محافظ IPv6: ${if (snapshot.blockIpv6Leak) "فعال" else "خاموش"}.")
                    appendLine("• روی شبکه‌های محدود، Cloudflare DoH یا Quad9 DoT بهترین پایداری را دارند.")
                }
                "هسته" in q || "libbox" in q || "sing-box" in q || "xray" in q -> {
                    appendLine("• وضعیت هسته بومی: ${if (snapshot.isNativeCoreLoaded) "بارگذاری‌شده (${snapshot.coreName})" else "نصب‌نشده — حالت تونل محلی"}.")
                    appendLine("• فایل libbox.aar را در app/libs/ قرار دهید تا ترافیک VLESS/VMess/Reality به‌صورت کامل رمزگذاری شود.")
                }
                "باتری" in q || "قطع" in q || "پس‌زمینه" in q -> {
                    appendLine("• وضعیت معافیت باتری: ${if (snapshot.batteryOptimizationIgnored) "معاف" else "محدود"} | Failover خودکار: ${if (snapshot.autoFailover) "فعال" else "خاموش"}.")
                    appendLine("• معافیت باتری و Failover را فعال کنید تا در صورت افت سرور، سیستم بدون قطع شدن به IP بعدی سوئیچ کند.")
                }
                else -> {
                    appendLine("• خلاصه زنده شبکه: ${snapshot.networkType} | ${snapshot.totalIps} IP (${snapshot.reachableIps} فعال) | بهترین پینگ: ${if (snapshot.minPingMs > 0) "${snapshot.minPingMs}ms" else "—"} | نمونه آموزشی: ${learning.trainingSamples}.")
                    appendLine("• برای تحلیل عمیق‌تر با مدل‌های ابری، اینترنت را وصل کرده و Gemini Hydrogen یا Flash-Lite را انتخاب کنید، یا از دکمه «اسکن و عیب‌یابی هوشمند» در همین حالت آفلاین استفاده نمایید.")
                }
            }
        }.trim()
    }
}
