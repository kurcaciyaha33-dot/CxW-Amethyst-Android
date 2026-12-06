package net.kdt.pojavlaunch

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Kotlin edition hub and Play-Store-aware Bedrock status page for CxW Launcher. */
class CxWHubActivity : Activity() {
    private val bedrockPackage = "com.mojang.minecraftpe"
    private val playStorePackage = "com.android.vending"
    private val grass = Color.rgb(82, 145, 47)
    private val cardColor = Color.rgb(39, 45, 34)
    private val muted = Color.rgb(195, 203, 185)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(20, 24, 16)
        window.navigationBarColor = Color.rgb(20, 24, 16)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.rgb(27, 30, 24))
            isFillViewport = true
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(24))
        }
        scroll.addView(content)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.cxw_grass_block)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        header.addView(logo, LinearLayout.LayoutParams(dp(58), dp(58)))
        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        heading.addView(label("CXW LAUNCHER", 22, Color.WHITE, true))
        heading.addView(label("Versi 2.22.1.0 • Pilih edisi", 13, muted))
        header.addView(heading)
        content.addView(header, margins(bottom = 18))

        content.addView(editionCard(
            "Minecraft: Java Edition",
            "Vanilla, Fabric, Forge, mod, resource pack, Java runtime, kontrol sentuh, keyboard, dan gamepad.",
            grass,
            "Buka launcher Java"
        ) { finish() })

        val status = inspectBedrock()
        val bedrockBody = when {
            !status.installed -> "Minecraft Bedrock belum terpasang. Package resmi: $bedrockPackage."
            status.playStoreInstalled -> "Terpasang • versi ${status.version} • installer Google Play Store."
            else -> "Package terdeteksi • versi ${status.version} • installer ${status.installer ?: "tidak diketahui"}. Tidak dibuka sebagai versi Play Store."
        }
        content.addView(editionCard(
            "Minecraft for Windows / Bedrock",
            "$bedrockBody\nLauncher hanya membuka Bedrock dari package resmi yang mencatat Google Play Store sebagai installer.",
            grass,
            if (status.playStoreInstalled) "Buka Minecraft Bedrock" else "Buka Google Play Store"
        ) {
            if (status.playStoreInstalled) openBedrock() else openBedrockStore()
        })

        content.addView(editionCard(
            "Minecraft Dungeons II",
            "Edisi ini tercatat di launcher desktop CxW. Tidak tersedia sebagai game Android yang dapat dijalankan launcher ini.",
            Color.rgb(205, 157, 54)
        ))
        content.addView(editionCard(
            "Minecraft Dungeons",
            "Edisi Windows/PC. Launcher Android tidak menjalankan executable Windows.",
            Color.rgb(205, 157, 54)
        ))
        content.addView(editionCard(
            "Minecraft Legends",
            "Edisi Windows/PC. Launcher Android tidak menjalankan executable Windows.",
            Color.rgb(62, 139, 196)
        ))

        val about = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = rounded(cardColor, grass, 1)
        }
        about.addView(label("Tentang CxW Launcher", 17, Color.WHITE, true))
        about.addView(label("Developer: CoCo X Who?\nTikTok & YouTube: @cocoxwho\nEmail: cocoxwho@gmail.com", 14, muted).apply {
            setPadding(0, dp(8), 0, 0)
        })
        content.addView(about, margins(top = 12))

        val back = action("Kembali ke Minecraft Java", grass) { finish() }
        content.addView(back, margins(top = 14))
        setContentView(scroll)
    }

    private data class BedrockStatus(
        val installed: Boolean,
        val version: String,
        val installer: String?,
        val playStoreInstalled: Boolean
    )

    @Suppress("DEPRECATION")
    private fun inspectBedrock(): BedrockStatus {
        val pm = packageManager
        val info: PackageInfo = try {
            if (Build.VERSION.SDK_INT >= 33) {
                pm.getPackageInfo(bedrockPackage, android.content.pm.PackageManager.PackageInfoFlags.of(0))
            } else {
                pm.getPackageInfo(bedrockPackage, 0)
            }
        } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
            return BedrockStatus(false, "", null, false)
        }

        val installer = try {
            if (Build.VERSION.SDK_INT >= 30) {
                pm.getInstallSourceInfo(bedrockPackage).installingPackageName
            } else {
                pm.getInstallerPackageName(bedrockPackage)
            }
        } catch (_: Exception) {
            null
        }
        val version = info.versionName?.takeIf { it.isNotBlank() }
            ?: if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toString() else info.versionCode.toString()
        return BedrockStatus(true, version, installer, installer == playStorePackage)
    }

    private fun openBedrock() {
        val launch = packageManager.getLaunchIntentForPackage(bedrockPackage)
        if (launch != null) startActivity(launch) else openBedrockStore()
    }

    private fun openBedrockStore() {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$bedrockPackage"))
        try {
            startActivity(market)
        } catch (_: ActivityNotFoundException) {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$bedrockPackage")))
        }
    }

    private fun editionCard(
        title: String,
        description: String,
        accent: Int,
        buttonTitle: String? = null,
        onClick: (() -> Unit)? = null
    ): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = rounded(cardColor, accent, 1)
        }
        card.addView(label(title, 17, Color.WHITE, true))
        card.addView(label(description, 13, muted).apply {
            setPadding(0, dp(6), 0, if (buttonTitle == null) 0 else dp(10))
        })
        if (buttonTitle != null && onClick != null) card.addView(action(buttonTitle, accent, onClick))
        return card.also { it.layoutParams = margins(bottom = 12) }
    }

    private fun action(title: String, color: Int, click: () -> Unit): TextView = label(title, 14, Color.WHITE, true).apply {
        gravity = Gravity.CENTER
        setPadding(dp(12), dp(10), dp(12), dp(10))
        background = rounded(color, color, 0)
        isClickable = true
        isFocusable = true
        setOnClickListener { click() }
    }

    private fun label(text: String, size: Int, color: Int, bold: Boolean = false) = TextView(this).apply {
        this.text = text
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    }

    private fun rounded(fill: Int, stroke: Int, width: Int): GradientDrawable = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = 0f
        if (width > 0) setStroke(dp(width), stroke)
    }

    private fun margins(top: Int = 0, bottom: Int = 0) = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply {
        topMargin = dp(top)
        bottomMargin = dp(bottom)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
