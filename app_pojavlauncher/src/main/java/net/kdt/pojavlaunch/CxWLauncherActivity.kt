package net.kdt.pojavlaunch

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.Button
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import com.kdt.mcgui.mcAccountSpinner
import net.kdt.pojavlaunch.extra.ExtraConstants
import net.kdt.pojavlaunch.extra.ExtraCore
import net.kdt.pojavlaunch.lifecycle.ContextAwareDoneListener
import net.kdt.pojavlaunch.modloaders.FabriclikeDownloadTask
import net.kdt.pojavlaunch.modloaders.FabriclikeUtils
import net.kdt.pojavlaunch.modloaders.ForgeDownloadTask
import net.kdt.pojavlaunch.modloaders.ForgeUtils
import net.kdt.pojavlaunch.modloaders.ModloaderDownloadListener
import net.kdt.pojavlaunch.prefs.LauncherPreferences
import net.kdt.pojavlaunch.tasks.AsyncMinecraftDownloader
import net.kdt.pojavlaunch.tasks.MinecraftDownloader
import net.kdt.pojavlaunch.value.MinecraftAccount
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale

/** CxW's Android UI. LauncherActivity remains the game/auth/download engine host. */
class CxWLauncherActivity : LauncherActivity() {
    private val bg = Color.rgb(32, 32, 32)
    private val sidebarBg = Color.rgb(20, 20, 20)
    private val card = Color.rgb(41, 41, 41)
    private val cardHover = Color.rgb(52, 52, 52)
    private val text = Color.rgb(242, 242, 242)
    private val subtle = Color.rgb(168, 168, 168)
    private val green = Color.rgb(82, 165, 53)
    private val greenDark = Color.rgb(29, 77, 19)
    private val gold = Color.rgb(215, 169, 40)
    private val blue = Color.rgb(44, 143, 214)

    private val pages = listOf(
        "Home", "Minecraft: Java Edition", "Minecraft for Windows",
        "Minecraft Dungeons II", "Minecraft Dungeons", "Minecraft Legends",
        "What's New", "Settings", "Game Log"
    )
    private val pageTabs = mapOf(
        0 to listOf("Home", "What's New", "Java Patch Notes", "Bedrock Patch Notes"),
        1 to listOf("Play", "Installations", "Realms", "Skins", "Patch Notes", "Mods", "Resource Packs", "Controls"),
        2 to listOf("Play", "Installations", "Realms", "Skins", "Add-On", "Patch Notes"),
        3 to listOf("Play", "FAQ", "Installation", "Patch Notes"),
        4 to listOf("Play", "DLC", "FAQ", "Installation", "Patch Notes"),
        5 to listOf("Play", "FAQ", "Installation", "Patch Notes"),
        6 to listOf("News", "Java Patch Notes", "Bedrock Patch Notes")
    )
    private val selectedTabs = mutableMapOf<Int, String>()
    private var selectedPage = 0
    private var profileDialogIconCallback: ((String) -> Unit)? = null
    private var pendingForgeInstall: PendingForgeInstall? = null
    private lateinit var contentHost: LinearLayout
    private lateinit var pageTitle: TextView
    private lateinit var tabStrip: LinearLayout
    private lateinit var pageBody: LinearLayout
    private lateinit var playBar: LinearLayout
    private lateinit var accountButton: TextView
    private lateinit var navButtons: List<TextView>

    private val javaFilePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) Tools.launchModInstaller(this, uri)
    }
    private val resourcePackPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importResourcePack(uri)
    }
    private val iconFilePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input)?.let { bitmap -> profileDialogIconCallback?.invoke(iconData(bitmap)) }
            }
        } catch (error: Exception) {
            Toast.makeText(this, "Ikon tidak dapat dibaca: ${error.message}", Toast.LENGTH_LONG).show()
        }
    }

    /** Replaces the inherited launcher page with CxW UI while preserving hidden backend views. */
    override fun setContentView(layoutResID: Int) {
        if (layoutResID != R.layout.activity_pojav_launcher) {
            super.setContentView(layoutResID)
            return
        }
        val host = FrameLayout(this)
        val backend = FrameLayout(this).apply {
            visibility = View.INVISIBLE
            isFocusable = false
            isClickable = false
        }
        layoutInflater.inflate(layoutResID, backend, true)
        host.addView(backend, FrameLayout.LayoutParams(1, 1, Gravity.TOP or Gravity.START))
        host.addView(buildCxwUi(), FrameLayout.LayoutParams(-1, -1))
        super.setContentView(host)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedPage = (savedInstanceState?.getInt("cxw_selected_page") ?: 0).coerceIn(0, pages.lastIndex)
        pageTabs.keys.forEach { page ->
            savedInstanceState?.getString("cxw_tab_$page")?.let { selectedTabs[page] = it }
        }
        LauncherProfiles.load()
        ensureSelectedProfile()
        refreshPage()
        refreshAccountButton()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("cxw_selected_page", selectedPage)
        selectedTabs.forEach { (page, tab) -> outState.putString("cxw_tab_$page", tab) }
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        applyPendingForgeProfile()
        if (::accountButton.isInitialized) refreshAccountButton()
    }

    private fun buildCxwUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(8), dp(12), dp(8))
            setBackgroundColor(Color.rgb(27, 27, 27))
        }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.cxw_grass_block)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        top.addView(logo, LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(10) })
        val brandColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brandColumn.addView(label("CxW Launcher", 19, text, true))
        brandColumn.addView(label("MINECRAFT GAME LIBRARY  ·  v${BuildConfig.VERSION_NAME}", 10, green, true))
        top.addView(brandColumn, LinearLayout.LayoutParams(0, -2, 1f))
        accountButton = label("Belum masuk  ▾", 13, text, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = box(card, Color.rgb(70, 70, 70))
            setOnClickListener { showAccountMenu() }
        }
        top.addView(accountButton)
        root.addView(top)

        val tablet = resources.configuration.screenWidthDp >= 650
        if (tablet) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(buildNavigation(false), LinearLayout.LayoutParams(dp(194), -1))
            contentHost = createContentHost()
            row.addView(contentHost, LinearLayout.LayoutParams(0, -1, 1f))
            root.addView(row, LinearLayout.LayoutParams(-1, 0, 1f))
        } else {
            contentHost = createContentHost()
            root.addView(contentHost, LinearLayout.LayoutParams(-1, 0, 1f))
            root.addView(buildNavigation(true))
        }
        refreshPage()
        return root
    }

    private fun createContentHost(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(bg)
        pageTitle = label("Home", 18, text, true)
        pageTitle.setPadding(dp(18), dp(13), dp(18), dp(9))
        addView(pageTitle)
        val tabsScroll = HorizontalScrollView(this@CxWLauncherActivity).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(Color.rgb(31, 31, 31))
        }
        tabStrip = LinearLayout(this@CxWLauncherActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12), 0, dp(12), 0)
        }
        tabsScroll.addView(tabStrip)
        addView(tabsScroll)
        val scroll = ScrollView(this@CxWLauncherActivity).apply { isFillViewport = true }
        pageBody = LinearLayout(this@CxWLauncherActivity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(20))
        }
        scroll.addView(pageBody)
        addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        playBar = LinearLayout(this@CxWLauncherActivity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(10))
            setBackgroundColor(Color.rgb(31, 31, 31))
        }
        addView(playBar)
    }

    private fun buildNavigation(bottom: Boolean): View {
        val container = if (bottom) HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(sidebarBg)
        } else ScrollView(this).apply { setBackgroundColor(sidebarBg) }
        val column = LinearLayout(this).apply {
            orientation = if (bottom) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            setPadding(if (bottom) dp(4) else dp(8), dp(6), if (bottom) dp(4) else dp(8), dp(6))
        }
        val buttons = pages.mapIndexed { index, name ->
            val iconName = when (index) {
                2 -> "cxw_nav_windows"
                3 -> "cxw_nav_dungeons2"
                4 -> "cxw_nav_dungeons"
                5 -> "cxw_nav_legends"
                6 -> "cxw_nav_news"
                7 -> "cxw_nav_settings"
                8 -> "cxw_nav_news"
                else -> "cxw_grass_block"
            }
            val button = label(name, if (bottom) 10 else 12, text, index == selectedPage).apply {
                gravity = if (bottom) Gravity.CENTER else Gravity.CENTER_VERTICAL
                setPadding(dp(9), dp(if (bottom) 10 else 13), dp(9), dp(if (bottom) 10 else 13))
                val iconId = resources.getIdentifier(iconName, "drawable", packageName)
                if (iconId != 0) getDrawable(iconId)?.mutate()?.let { drawable ->
                    val size = dp(if (bottom) 20 else 26)
                    drawable.setBounds(0, 0, size, size)
                    setCompoundDrawablesRelative(drawable, null, null, null)
                    compoundDrawablePadding = dp(8)
                }
                isClickable = true
                isFocusable = true
                setOnClickListener { selectedPage = index; refreshPage(); updateNavigation() }
            }
            val params = if (bottom) LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(4) }
                else LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(3) }
            column.addView(button, params)
            button
        }
        navButtons = buttons
        if (bottom) container.addView(column) else container.addView(column)
        return container
    }

    private fun updateNavigation() {
        if (!::navButtons.isInitialized) return
        navButtons.forEachIndexed { index, button ->
            val active = index == selectedPage
            button.background = box(if (active) Color.rgb(58, 58, 58) else Color.TRANSPARENT,
                if (active) pageAccent() else Color.TRANSPARENT)
            button.setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    private fun refreshPage() {
        if (!::contentHost.isInitialized) return
        pageTitle.text = pages[selectedPage].uppercase(Locale.ROOT)
        pageTitle.setTextColor(pageAccent())
        tabStrip.removeAllViews()
        val tabs = pageTabs[selectedPage].orEmpty()
        val selected = selectedTabs.getOrPut(selectedPage) { tabs.firstOrNull().orEmpty() }
        tabs.forEach { tab ->
            val active = selected == tab
            val button = label(tab, 13, if (active) text else subtle, active).apply {
                setPadding(dp(12), dp(11), dp(12), dp(9))
                isClickable = true
                isFocusable = true
                background = box(Color.TRANSPARENT, if (active) pageAccent() else Color.TRANSPARENT, if (active) 2 else 0)
                setOnClickListener { selectedTabs[selectedPage] = tab; refreshPage() }
            }
            tabStrip.addView(button)
        }
        pageBody.removeAllViews()
        when (selectedPage) {
            0 -> renderHome(selected)
            1 -> renderJava(selected)
            2 -> renderBedrock(selected)
            3 -> renderExternalEdition(selected, "Minecraft Dungeons II", gold, "https://www.minecraft.net/en-us/about-dungeons-ii")
            4 -> renderExternalEdition(selected, "Minecraft Dungeons", gold, "https://www.minecraft.net/en-us/about-dungeons")
            5 -> renderExternalEdition(selected, "Minecraft Legends", blue, "https://www.minecraft.net/en-us/about-legends")
            6 -> renderNews(selected)
            7 -> renderSettings()
            8 -> renderGameLog()
        }
        updatePlayBar()
        updateNavigation()
    }

    private fun renderHome(tab: String) {
        if (tab.endsWith("Patch Notes")) {
            patchNotes(tab.startsWith("Java"))
            return
        }
        if (tab == "What's New") {
            newsCards()
            return
        }
        val banner = cardLayout()
        val bannerImage = ImageView(this).apply {
            val id = resources.getIdentifier("cxw_home_banner", "drawable", packageName)
            if (id != 0) setImageResource(id)
            scaleType = ImageView.ScaleType.CENTER_CROP
            adjustViewBounds = true
            minimumHeight = dp(150)
        }
        banner.addView(bannerImage, LinearLayout.LayoutParams(-1, dp(176)))
        banner.addView(label("YOUR MINECRAFT JOURNEY", 11, green, true).apply { setPadding(dp(15), dp(12), dp(15), 0) })
        banner.addView(label("Play Minecraft your way", 23, text, true).apply { setPadding(dp(15), dp(3), dp(15), 0) })
        banner.addView(label("Java, Bedrock and more, together in your CxW library.", 13, subtle).apply { setPadding(dp(15), dp(5), dp(15), dp(14)) })
        pageBody.addView(banner, margins(bottom = 16))

        pageBody.addView(label("MY GAMES", 14, text, true), margins(bottom = 8))
        listOf(
            Triple("Minecraft: Java Edition", "Fabric · Forge · Vanilla", green),
            Triple("Minecraft for Windows", "Bedrock Edition", green),
            Triple("Minecraft Dungeons II", "Action-adventure", gold),
            Triple("Minecraft Dungeons", "Action-adventure", gold),
            Triple("Minecraft Legends", "Action-strategy", blue)
        ).forEachIndexed { item, tuple ->
            pageBody.addView(gameCard(tuple.first, tuple.second, tuple.third) {
                selectedPage = item + 1
                selectedTabs[selectedPage] = "Play"
                refreshPage()
            }, margins(bottom = 8))
        }
        val video = cardLayout(horizontal = true)
        video.addView(TextView(this).apply {
            text = "▶"
            textSize = 32f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = box(Color.rgb(15, 15, 15), Color.rgb(80, 80, 80))
        }, LinearLayout.LayoutParams(dp(86), dp(68)))
        val copy = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        copy.addView(label("FEATURED VIDEO", 10, green, true))
        copy.addView(label("Official Minecraft Trailer", 15, text, true).apply { setPadding(0, dp(4), 0, dp(4)) })
        copy.addView(label("Watch the original Minecraft trailer.", 12, subtle))
        video.addView(copy, LinearLayout.LayoutParams(0, -2, 1f))
        video.setOnClickListener { openVideo() }
        pageBody.addView(video, margins(top = 8, bottom = 12))
        pageBody.addView(actionButton("WATCH TRAILER", green) { openVideo() }, margins(bottom = 6))
    }

    private fun renderJava(tab: String) {
        when (tab) {
            "Installations" -> renderInstallations()
            "Mods" -> renderMods()
            "Resource Packs" -> renderResourcePacks()
            "Controls" -> renderControls()
            "Patch Notes" -> patchNotes(true)
            "Realms" -> infoCard("Minecraft Realms", "Kelola langganan dan server Realms melalui layanan resmi Minecraft.", "OPEN REALMS") {
                openUrl("https://www.minecraft.net/en-us/realms")
            }
            "Skins" -> infoCard("Minecraft Skins", "Skin akun Java dikelola lewat profil Minecraft resmi.", "OPEN PROFILE") {
                openUrl("https://www.minecraft.net/msaprofile/mygames/editions/java")
            }
            else -> {
                pageBody.addView(heroCard("MINECRAFT: JAVA EDITION", "Jelajahi versi Vanilla, Fabric, dan Forge menggunakan runtime Java Android."), margins(bottom = 14))
                pageBody.addView(selectedProfileCard(), margins(bottom = 14))
                pageBody.addView(actionButton("PLAY", green) { launchJava() }, margins(bottom = 12))
                pageBody.addView(actionButton("NEW INSTALLATION", cardHover) { showProfileDialog() }, margins(bottom = 12))
                pageBody.addView(actionButton("INSTALL / REPAIR GAME FILES", cardHover) { startVersionDownload() }, margins(bottom = 12))
                pageBody.addView(label("Java Runtime Manager", 15, text, true), margins(top = 12, bottom = 4))
                pageBody.addView(label("Runtime Java 8 / 17 / 21 yang cocok diunduh otomatis saat versi game membutuhkannya.", 13, subtle))
            }
        }
    }

    private fun renderInstallations() {
        val profiles = LauncherProfiles.mainProfileJson.profiles
        pageBody.addView(actionButton("+  NEW INSTALLATION", green) { showProfileDialog() }, margins(bottom = 12))
        if (profiles.isEmpty()) {
            pageBody.addView(label("Belum ada instalasi. Buat instalasi untuk mulai bermain.", 14, subtle))
        }
        val selected = currentProfileId()
        profiles.forEach { (id, profile) ->
            val row = cardLayout(horizontal = true)
            row.addView(profileIcon(profile.icon), LinearLayout.LayoutParams(dp(48), dp(48)))
            val detail = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, dp(4), 0) }
            detail.addView(label(profile.name?.ifBlank { "Minecraft (${profile.lastVersionId})" } ?: "Minecraft (${profile.lastVersionId})", 15, text, true))
            detail.addView(label("${profile.lastVersionId ?: "Unknown"}  ·  Java Edition", 12, subtle).apply { setPadding(0, dp(4), 0, 0) })
            row.addView(detail, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(label(if (id == selected) "ACTIVE" else "SELECT", 10, if (id == selected) green else subtle, true).apply {
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(8), dp(8), dp(8))
                setOnClickListener { selectProfile(id); refreshPage() }
            })
            pageBody.addView(row, margins(bottom = 8))
            val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            actions.addView(smallButton("Edit") { showProfileDialog(id) }, weightParams())
            actions.addView(smallButton("Game folder") { openGameFolder(profile) }, weightParams())
            actions.addView(smallButton("Delete") { deleteProfile(id) }, weightParams())
            pageBody.addView(actions, margins(bottom = 14))
        }
    }

    private fun renderMods() {
        val dir = File(activeGameDir(), "mods")
        val installed = dir.listFiles()?.filter { it.isFile }.orEmpty()
        infoHeader("MODS", "Instal mod JAR atau impor modpack Fabric/Forge. Direktori aktif:\n${dir.absolutePath}")
        installed.forEach { item -> pageBody.addView(fileCard(item.name, "${item.length() / 1024} KB"), margins(bottom = 6)) }
        pageBody.addView(actionButton("ADD MOD JAR", green) { javaFilePicker.launch(arrayOf("application/java-archive", "application/octet-stream")) }, margins(top = 8, bottom = 8))
        pageBody.addView(actionButton("IMPORT MODPACK (.zip / .mrpack)", cardHover) { modpackImportLauncher.launch(arrayOf("zip", "mrpack")) }, margins(bottom = 8))
        pageBody.addView(actionButton("OPEN MODS FOLDER", cardHover) { openFolder(dir) })
    }

    private fun renderResourcePacks() {
        val dir = File(activeGameDir(), "resourcepacks").apply { mkdirs() }
        infoHeader("RESOURCE PACKS", "Pilih arsip ZIP / MCPACK untuk menyalinnya ke folder resourcepacks aktif.")
        dir.listFiles()?.filter { it.isFile }?.forEach { pageBody.addView(fileCard(it.name, "${it.length() / 1024} KB"), margins(bottom = 6)) }
        pageBody.addView(actionButton("ADD RESOURCE PACK", green) {
            resourcePackPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
        }, margins(top = 8, bottom = 8))
        pageBody.addView(actionButton("OPEN RESOURCE PACKS FOLDER", cardHover) { openFolder(dir) })
    }

    private fun renderControls() {
        infoCard("Touch Controls", "Atur posisi tombol, ukuran, transparansi, mouse, keyboard, dan gamepad pada layar Minecraft.", "OPEN CONTROL EDITOR") {
            startActivity(Intent(this, CustomControlsActivity::class.java))
        }
        pageBody.addView(actionButton("IMPORT / SHARE CONTROL LAYOUT", cardHover) {
            openUrl("https://github.com/AngelAuraMC/Amethyst-Android")
        }, margins(top = 8))
    }

    private fun renderBedrock(tab: String) {
        when (tab) {
            "Patch Notes" -> patchNotes(false)
            "Realms" -> infoCard("Minecraft Realms", "Realms Bedrock memerlukan klien Minecraft resmi.", "OPEN REALMS") { openUrl("https://www.minecraft.net/en-us/realms") }
            "Skins" -> infoCard("Bedrock Skins", "Gunakan Minecraft Bedrock resmi untuk mengganti skin dan mengelola Marketplace.", "OPEN MINECRAFT") { openBedrock() }
            "Add-On" -> infoCard("Bedrock Add-Ons", "Add-on diimpor melalui Minecraft Bedrock resmi. Launcher Android hanya mengelola versi yang dikirim Play Store.", "OPEN STORE") { openBedrockStore() }
            "Installations" -> bedrockStatusCard()
            else -> {
                pageBody.addView(heroCard("MINECRAFT FOR WINDOWS", "Android hanya membuka aplikasi Minecraft Bedrock asli yang sudah terpasang dari Google Play."), margins(bottom = 14))
                bedrockStatusCard()
            }
        }
    }

    private fun bedrockStatusCard() {
        val status = inspectBedrock()
        val installedText = if (!status.installed) "Belum terpasang" else "Terpasang · ${status.version}"
        val sourceText = status.installer ?: "Sumber instalasi tidak tersedia"
        pageBody.addView(infoCardView("OFFICIAL BEDROCK STATUS", "$installedText\nPackage: com.mojang.minecraftpe\nInstaller: $sourceText"))
        val action = when {
            !status.installed -> "INSTALL FROM GOOGLE PLAY"
            status.playStoreInstalled -> "PLAY MINECRAFT BEDROCK"
            else -> "OPEN OFFICIAL GOOGLE PLAY PAGE"
        }
        pageBody.addView(actionButton(action, green) {
            if (status.installed && status.playStoreInstalled) openBedrock() else openBedrockStore()
        }, margins(top = 10))
    }

    private fun renderExternalEdition(tab: String, name: String, accent: Int, url: String) {
        when (tab) {
            "Patch Notes" -> infoCard("$name Patch Notes", "Buka berita dan pembaruan dari situs Minecraft resmi.", "OFFICIAL NEWS") { openUrl(url) }
            "FAQ" -> infoCard("$name FAQ", "Informasi bantuan dan platform tersedia pada halaman resmi game.", "OPEN FAQ") { openUrl(url) }
            "Installation" -> infoCard("Install $name", "Versi PC dikelola oleh Microsoft Store atau Steam. Android tidak menjalankan executable Windows.", "OFFICIAL GAME PAGE") { openUrl(url) }
            "DLC" -> infoCard("Downloadable Content", "Kelola DLC dari platform tempat game dibeli.", "OPEN GAME PAGE") { openUrl(url) }
            else -> {
                pageBody.addView(heroCard(name.uppercase(Locale.ROOT), "Game ini tetap ditampilkan dalam library CxW. Versi Android dari launcher tidak menjalankan game Windows."), margins(bottom = 12))
                pageBody.addView(actionButton("OPEN OFFICIAL GAME PAGE", accent) { openUrl(url) })
            }
        }
    }

    private fun renderNews(tab: String) {
        when (tab) {
            "Java Patch Notes" -> patchNotes(true)
            "Bedrock Patch Notes" -> patchNotes(false)
            else -> newsCards()
        }
    }

    private fun newsCards() {
        pageBody.addView(label("WHAT'S NEW", 17, text, true), margins(bottom = 10))
        pageBody.addView(imageNewsCard("Minecraft Java Edition", "Pembaruan, versi rilis, dan snapshot Java Edition.", green) { openUrl("https://www.minecraft.net/en-us/articles") }, margins(bottom = 8))
        pageBody.addView(imageNewsCard("Minecraft Bedrock Edition", "Berita dan catatan pembaruan Bedrock Edition.", green) { openUrl("https://feedback.minecraft.net/hc/en-us/sections/360001186971-Release-Changelogs") }, margins(bottom = 8))
        pageBody.addView(imageNewsCard("Minecraft Dungeons & Legends", "Berita resmi untuk seluruh game dalam library.", blue) { openUrl("https://www.minecraft.net/en-us/articles") }, margins(bottom = 8))
    }

    private fun patchNotes(javaEdition: Boolean) {
        val version = currentProfile()?.lastVersionId ?: "latest-release"
        pageBody.addView(ImageView(this).apply {
            val id = resources.getIdentifier("cxw_home_banner", "drawable", packageName)
            if (id != 0) setImageResource(id)
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = box(Color.rgb(22, 22, 22), Color.rgb(58, 58, 58))
        }, LinearLayout.LayoutParams(-1, dp(150)).apply { bottomMargin = dp(12) })
        pageBody.addView(heroCard(if (javaEdition) "JAVA PATCH NOTES" else "BEDROCK PATCH NOTES", "Versi aktif: $version"), margins(bottom = 12))
        pageBody.addView(label("Versi game", 14, text, true), margins(bottom = 6))
        pageBody.addView(label("Release notes memuat ringkasan, gambar, dan tautan informasi resmi. Buka halaman Minecraft untuk membaca artikel terbaru.", 13, subtle), margins(bottom = 12))
        pageBody.addView(actionButton("OPEN OFFICIAL PATCH NOTES", green) {
            openUrl(if (javaEdition) "https://www.minecraft.net/en-us/articles" else "https://feedback.minecraft.net/hc/en-us/sections/360001186971-Release-Changelogs")
        })
    }

    private fun renderSettings() {
        infoCard("Minecraft Java", "Folder game: ${Tools.DIR_GAME_NEW}\nFolder launcher: ${Tools.DIR_GAME_HOME}", "OPEN GAME FOLDER") {
            openFolder(File(Tools.DIR_GAME_NEW))
        }
        pageBody.addView(infoCardView("ANDROID RUNTIME", "Java runtime, game files, libraries, natives, and assets download through the Android game engine."), margins(top = 10))
        pageBody.addView(actionButton("TOUCH CONTROLS", cardHover) { startActivity(Intent(this, CustomControlsActivity::class.java)) }, margins(top = 10))
        pageBody.addView(infoCardView("DEVELOPER & MEDIA", "Name: CoCo X Who?\nTikTok & YouTube: @cocoxwho\nEmail: cocoxwho@gmail.com"), margins(top = 10))
        pageBody.addView(actionButton("OPEN YOUTUBE", cardHover) { openUrl("https://www.youtube.com/@cocoxwho") }, margins(top = 8))
        pageBody.addView(actionButton("EMAIL DEVELOPER", cardHover) { openUrl("mailto:cocoxwho@gmail.com") }, margins(top = 8))
        pageBody.addView(label("Azure client ID tidak diatur melalui Settings. Build developer dapat menyematkan CXW_AZURE_CLIENT_ID.", 12, subtle).apply { setPadding(0, dp(14), 0, 0) }, margins(top = 8))
    }

    private fun renderGameLog() {
        val logFile = File(Tools.DIR_GAME_HOME, "latestlog.txt")
        pageBody.addView(label("GAME LOG", 17, text, true), margins(bottom = 8))
        val log = try { if (logFile.exists()) logFile.readText().takeLast(24000) else "Belum ada latestlog.txt. Jalankan Java Edition untuk menghasilkan log." }
        catch (error: Exception) { "Log tidak dapat dibaca: ${error.message}" }
        pageBody.addView(TextView(this).apply {
            this.text = log
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextColor(this@CxWLauncherActivity.text)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = box(Color.rgb(21, 22, 24), Color.rgb(55, 55, 55))
        })
        pageBody.addView(actionButton("SHARE LATEST LOG", cardHover) { Tools.shareLog(this) }, margins(top = 8))
        pageBody.addView(actionButton("REFRESH LOG", cardHover) { refreshPage() }, margins(top = 8))
    }

    private fun updatePlayBar() {
        playBar.removeAllViews()
        val show = selectedPage == 0 || selectedPage == 1 || selectedPage == 2
        playBar.visibility = if (show) View.VISIBLE else View.GONE
        if (!show) return
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val title = when (selectedPage) {
            0 -> "Minecraft: Java Edition"
            1 -> currentProfile()?.let { "${it.name?.ifBlank { "Minecraft" } ?: "Minecraft"}  ·  ${it.lastVersionId}" } ?: "Minecraft Java Edition"
            else -> "Minecraft for Windows"
        }
        row.addView(label(title, 12, subtle, true), LinearLayout.LayoutParams(0, -2, 1f))
        val button = actionButton(if (selectedPage == 2) "PLAY BEDROCK" else "PLAY", green) {
            if (selectedPage == 2) {
                val status = inspectBedrock()
                if (status.installed && status.playStoreInstalled) openBedrock() else openBedrockStore()
            } else launchJava()
        }
        button.textSize = 16f
        button.background = box(green, greenDark, 2, 0)
        row.addView(button, LinearLayout.LayoutParams(dp(176), dp(50)))
        playBar.addView(row)
    }

    private fun selectedProfileCard(): View {
        val profile = currentProfile()
        val row = cardLayout(horizontal = true)
        row.addView(profileIcon(profile?.icon), LinearLayout.LayoutParams(dp(44), dp(44)))
        val data = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0) }
        data.addView(label(profile?.name?.ifBlank { "Minecraft" } ?: "Minecraft", 15, text, true))
        data.addView(label("${profile?.lastVersionId ?: "Belum ada versi"}  ·  Tap to select installation", 12, subtle).apply { setPadding(0, dp(4), 0, 0) })
        row.addView(data, LinearLayout.LayoutParams(0, -2, 1f))
        row.setOnClickListener { selectProfileDialog() }
        return row
    }

    private fun showAccountMenu() {
        val names = accountNames()
        val options = mutableListOf<String>()
        if (names.isNotEmpty()) options.addAll(names.map { "Use $it" })
        options.add("Add Microsoft account")
        options.add("Add Offline account")
        options.add("Ely.by account")
        AlertDialog.Builder(this).setTitle("Minecraft account").setItems(options.toTypedArray()) { _, index ->
            val selected = options[index]
            when {
                selected.startsWith("Use ") -> selectAccount(selected.removePrefix("Use "))
                selected == "Add Microsoft account" -> startActivity(Intent(this, CxWMicrosoftLoginActivity::class.java))
                selected == "Add Offline account" -> showOfflineLogin()
                else -> showElyLogin()
            }
        }.show()
    }

    private fun showOfflineLogin() {
        val input = EditText(this).apply {
            hint = "Username (3–16 characters)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setSingleLine()
        }
        AlertDialog.Builder(this).setTitle("Offline account")
            .setMessage("Choose a Minecraft username for offline play.")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Add", null)
            .create().also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val username = input.text.toString().trim()
                        val valid = username.matches(Regex("^[A-Za-z0-9_]{3,16}$"))
                        if (!valid) input.error = "Gunakan 3–16 huruf, angka, atau _"
                        else {
                            ExtraCore.setValue(ExtraConstants.MOJANG_LOGIN_TODO, arrayOf(username, ""))
                            dialog.dismiss()
                            refreshAccountButton()
                        }
                    }
                }
                dialog.show()
            }
    }

    private fun showElyLogin() {
        val form = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(8), dp(22), 0) }
        val username = EditText(this).apply { hint = "Ely.by username or email"; setSingleLine() }
        val password = EditText(this).apply {
            hint = "Password (2FA: password:token)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine()
        }
        form.addView(username)
        form.addView(password, margins(top = 8))
        val dialog = AlertDialog.Builder(this).setTitle("Sign in with Ely.by")
            .setMessage("Account credentials are sent to Ely.by authentication. The authlib-injector runtime is installed for Java Edition.")
            .setView(form).setNegativeButton("Cancel", null).setPositiveButton("Sign in", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val user = username.text.toString().trim()
                val secret = password.text.toString()
                if (user.isBlank() || secret.isBlank()) {
                    username.error = if (user.isBlank()) "Enter your Ely.by username" else null
                    password.error = if (secret.isBlank()) "Enter your password" else null
                    return@setOnClickListener
                }
                dialog.dismiss()
                Toast.makeText(this, "Signing in to Ely.by…", Toast.LENGTH_LONG).show()
                Thread {
                    try {
                        val response = postElyAuth(user, secret)
                        val profile = response.getJSONObject("selectedProfile")
                        val account = MinecraftAccount().apply {
                            this.username = profile.getString("name")
                            profileId = profile.getString("id")
                            accessToken = response.getString("accessToken")
                            clientToken = response.getString("clientToken")
                            isElyBy = true
                        }
                        ensureAuthlibInjector()
                        account.save()
                        PojavProfile.setCurrentProfile(this, account.username)
                        runOnUiThread {
                            findViewById<mcAccountSpinner>(R.id.account_spinner)?.reloadAccounts(account.username)
                            refreshAccountButton()
                            Toast.makeText(this, "Signed in as ${account.username}", Toast.LENGTH_LONG).show()
                        }
                    } catch (error: Exception) {
                        runOnUiThread {
                            val message = error.message ?: "Ely.by sign in failed"
                            AlertDialog.Builder(this).setTitle("Ely.by sign in failed").setMessage(message)
                                .setPositiveButton("OK", null).show()
                        }
                    }
                }.start()
            }
        }
        dialog.show()
    }

    private fun postElyAuth(username: String, password: String): org.json.JSONObject {
        val connection = java.net.URL("https://authserver.ely.by/authenticate").openConnection() as java.net.HttpURLConnection
        connection.requestMethod = "POST"
        connection.connectTimeout = 20_000
        connection.readTimeout = 20_000
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        connection.setRequestProperty("User-Agent", "CxW Launcher Android")
        val body = org.json.JSONObject().apply {
            put("username", username)
            put("password", password)
            put("clientToken", java.util.UUID.randomUUID().toString().replace("-", ""))
            put("requestUser", true)
        }
        connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
        val payload = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        val response = if (payload.isBlank()) org.json.JSONObject() else org.json.JSONObject(payload)
        if (connection.responseCode !in 200..299) {
            var message = response.optString("errorMessage", "HTTP ${connection.responseCode}")
            if (message.contains("two factor", true)) message += " Enter password:token using your authenticator code."
            throw IllegalStateException("Ely.by: $message")
        }
        return response
    }

    private fun ensureAuthlibInjector(): File {
        val target = File(Tools.DIR_GAME_HOME, "authlib-injector.jar")
        if (target.exists() && target.length() > 10_000) return target
        val downloadUrls = mutableListOf<String>()
        try {
            val metadata = java.net.URL("https://authlib-injector.yushi.moe/artifact/latest.json").readText()
            downloadUrls.add(org.json.JSONObject(metadata).getString("download_url"))
        } catch (_: Exception) { }
        try {
            val releases = org.json.JSONObject(java.net.URL("https://api.github.com/repos/yushijinhun/authlib-injector/releases/latest").readText())
            val assets = releases.optJSONArray("assets")
            if (assets != null) for (index in 0 until assets.length()) {
                val item = assets.getJSONObject(index)
                if (item.optString("name").endsWith(".jar")) downloadUrls.add(item.getString("browser_download_url"))
            }
        } catch (_: Exception) { }
        target.parentFile?.mkdirs()
        var lastError: Exception? = null
        for (source in downloadUrls) {
            val temp = File(target.parentFile, target.name + ".part")
            try {
                val connection = java.net.URL(source).openConnection() as java.net.HttpURLConnection
                connection.connectTimeout = 20_000
                connection.readTimeout = 45_000
                connection.setRequestProperty("User-Agent", "CxW Launcher Android")
                connection.inputStream.use { input -> temp.outputStream().use(input::copyTo) }
                if (temp.length() <= 10_000) throw IllegalStateException("Downloaded authlib-injector file is incomplete")
                if (target.exists()) target.delete()
                if (!temp.renameTo(target)) throw IllegalStateException("Unable to save authlib-injector.jar")
                return target
            } catch (error: Exception) {
                lastError = error
                temp.delete()
            }
        }
        throw IllegalStateException("Could not download authlib-injector: ${lastError?.message ?: "no download URL"}")
    }

    private fun refreshAccountButton() {
        if (!::accountButton.isInitialized) return
        val account = findViewById<mcAccountSpinner>(R.id.account_spinner)?.getSelectedAccount()
        accountButton.text = account?.let { "${it.username}  ▾" } ?: "Sign in  ▾"
    }

    private fun accountNames(): List<String> = File(Tools.DIR_ACCOUNT_NEW).listFiles()
        ?.filter { it.isFile && it.name.endsWith(".json", true) }
        ?.map { it.name.removeSuffix(".json") }
        ?.sortedBy { it.lowercase(Locale.ROOT) }.orEmpty()

    private fun selectAccount(username: String) {
        val spinner = findViewById<mcAccountSpinner>(R.id.account_spinner)
        val adapter = spinner?.adapter ?: return
        for (i in 0 until adapter.count) {
            if (adapter.getItem(i)?.toString() == username) {
                spinner.setSelection(i)
                refreshAccountButton()
                return
            }
        }
        Toast.makeText(this, "Account tidak ditemukan", Toast.LENGTH_SHORT).show()
    }

    private fun launchJava() {
        val account = findViewById<mcAccountSpinner>(R.id.account_spinner)?.getSelectedAccount()
        if (account == null) {
            showAccountMenu()
            return
        }
        ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true)
    }

    private fun showProfileDialog(profileId: String? = null) {
        val original = profileId?.let { LauncherProfiles.mainProfileJson.profiles[it] }
        var chosenIcon = original?.icon ?: "data:image/png;base64,"
        val form = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(4)) }
        val name = EditText(this).apply { hint = "Installation name"; setSingleLine(); setText(original?.name.orEmpty()) }
        val version = EditText(this).apply { hint = "Minecraft version, e.g. 1.21.4"; setSingleLine(); setText(original?.lastVersionId ?: "1.21.4") }
        val loader = Spinner(this)
        loader.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("Vanilla", "Fabric", "Forge"))
        loader.setSelection(when {
            original?.lastVersionId?.contains("fabric", true) == true -> 1
            original?.lastVersionId?.contains("forge", true) == true -> 2
            else -> 0
        })
        form.addView(label("NAME", 11, subtle, true))
        form.addView(name, margins(top = 3, bottom = 10))
        form.addView(label("VERSION", 11, subtle, true))
        form.addView(version, margins(top = 3, bottom = 8))
        form.addView(label("INSTALLATION TYPE", 11, subtle, true))
        form.addView(loader, margins(top = 3, bottom = 8))
        val iconRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val preview = profileIcon(chosenIcon)
        iconRow.addView(preview, LinearLayout.LayoutParams(dp(40), dp(40)))
        iconRow.addView(actionButton("CHOOSE 32×32 ICON", cardHover) {
            profileDialogIconCallback = { picked -> chosenIcon = picked; preview.setImageDrawable(iconDrawable(picked)) }
            showIconPicker(chosenIcon)
        }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginStart = dp(10) })
        form.addView(iconRow, margins(top = 5))
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (original == null) "New Installation" else "Edit Installation")
            .setView(form)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val versionId = version.text.toString().trim()
                if (versionId.isBlank()) {
                    version.error = "Minecraft version wajib diisi"
                    return@setOnClickListener
                }
                val profile = original ?: MinecraftProfile()
                profile.name = name.text.toString().trim().ifBlank { "Minecraft ($versionId)" }
                profile.icon = chosenIcon
                val selectedLoader = loader.selectedItem?.toString() ?: "Vanilla"
                if (selectedLoader == "Fabric") {
                    dialog.dismiss()
                    installFabric(versionId, profile.name, chosenIcon)
                    return@setOnClickListener
                }
                if (selectedLoader == "Forge") {
                    dialog.dismiss()
                    installForge(versionId, profile.name, chosenIcon)
                    return@setOnClickListener
                }
                profile.lastVersionId = versionId
                val id = profileId ?: LauncherProfiles.getFreeProfileKey()
                LauncherProfiles.mainProfileJson.profiles[id] = profile
                LauncherProfiles.write()
                selectProfile(id)
                dialog.dismiss()
                refreshPage()
                Toast.makeText(this, "Instalasi ${profile.name} disimpan", Toast.LENGTH_SHORT).show()
            }
        }
        dialog.show()
    }

    private fun showIconPicker(current: String) {
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(10), dp(12), dp(12)) }
        val grid = android.widget.GridLayout(this).apply { columnCount = 6 }
        for (number in 1..64) {
            val resource = resources.getIdentifier("block_%02d".format(number), "drawable", packageName)
            if (resource == 0) continue
            val view = ImageView(this).apply {
                setImageResource(resource)
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(5), dp(5), dp(5), dp(5))
                background = box(card, Color.rgb(75, 75, 75))
                setOnClickListener {
                    val bitmap = BitmapFactory.decodeResource(resources, resource)
                    profileDialogIconCallback?.invoke(iconData(bitmap))
                    iconDialog?.dismiss()
                }
            }
            grid.addView(view, android.widget.GridLayout.LayoutParams().apply {
                width = dp(44); height = dp(44); setMargins(dp(3), dp(3), dp(3), dp(3))
            })
        }
        val gridScroll = ScrollView(this).apply { addView(grid) }
        wrap.addView(actionButton("+  ADD MY ICON", cardHover) {
            iconFilePicker.launch(arrayOf("image/png", "image/jpeg", "image/webp"))
            iconDialog?.dismiss()
        }, margins(bottom = 10))
        wrap.addView(gridScroll, LinearLayout.LayoutParams(-1, dp(280)))
        iconDialog = AlertDialog.Builder(this).setTitle("Choose installation icon")
            .setView(wrap).setNegativeButton("Cancel", null).create()
        iconDialog?.show()
    }

    private var iconDialog: AlertDialog? = null

    private fun deleteProfile(id: String) {
        val profile = LauncherProfiles.mainProfileJson.profiles[id] ?: return
        AlertDialog.Builder(this).setTitle("Delete ${profile.name}?")
            .setMessage("File game tidak dihapus.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete") { _, _ ->
                LauncherProfiles.mainProfileJson.profiles.remove(id)
                if (LauncherProfiles.mainProfileJson.profiles.isEmpty()) {
                    val fallback = MinecraftProfile.getDefaultProfile()
                    fallback.name = "Minecraft (1.7.10)"
                    LauncherProfiles.insertMinecraftProfile(fallback)
                }
                LauncherProfiles.write()
                val next = LauncherProfiles.mainProfileJson.profiles.keys.first()
                selectProfile(next)
                refreshPage()
            }.show()
    }

    private fun selectProfileDialog() {
        val entries = LauncherProfiles.mainProfileJson.profiles.entries.toList()
        AlertDialog.Builder(this).setTitle("Select Installation")
            .setItems(entries.map { "${it.value.name ?: "Minecraft"}  ·  ${it.value.lastVersionId ?: "Unknown"}" }.toTypedArray()) { _, index ->
                selectProfile(entries[index].key)
                refreshPage()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun selectProfile(id: String) {
        LauncherPreferences.DEFAULT_PREF.edit().putString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, id).apply()
    }

    private fun ensureSelectedProfile() {
        if (LauncherProfiles.mainProfileJson.profiles.isEmpty()) LauncherProfiles.load()
        val current = LauncherPreferences.DEFAULT_PREF.getString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, "")
        if (current.isNullOrBlank() || !LauncherProfiles.mainProfileJson.profiles.containsKey(current)) {
            selectProfile(LauncherProfiles.mainProfileJson.profiles.keys.first())
        }
    }

    private fun currentProfileId(): String = LauncherPreferences.DEFAULT_PREF.getString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, "").orEmpty()
    private fun currentProfile(): MinecraftProfile? = LauncherProfiles.mainProfileJson?.profiles?.get(currentProfileId())

    private fun startVersionDownload() {
        val profile = currentProfile() ?: return
        val normalized = AsyncMinecraftDownloader.normalizeVersionId(profile.lastVersionId)
        Toast.makeText(this, "Downloading Minecraft $normalized…", Toast.LENGTH_LONG).show()
        MinecraftDownloader().start(this, AsyncMinecraftDownloader.getListedVersion(normalized), normalized,
            object : AsyncMinecraftDownloader.DoneListener {
                override fun onDownloadDone() = runOnUiThread {
                    Toast.makeText(this@CxWLauncherActivity, "Minecraft $normalized is installed", Toast.LENGTH_LONG).show()
                }
                override fun onDownloadFailed(throwable: Throwable) = runOnUiThread {
                    Toast.makeText(this@CxWLauncherActivity, "Download failed: ${throwable.message}", Toast.LENGTH_LONG).show()
                }
            })
    }

    private fun installFabric(gameVersion: String, profileName: String, icon: String) {
        Toast.makeText(this, "Loading Fabric versions for Minecraft $gameVersion…", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val loaderVersion = FabriclikeUtils.FABRIC_UTILS.downloadLoaderVersions(gameVersion)
                    ?.firstOrNull { it.stable }?.version
                    ?: FabriclikeUtils.FABRIC_UTILS.downloadLoaderVersions(gameVersion)?.firstOrNull()?.version
                if (loaderVersion == null) throw IllegalStateException("Fabric has no compatible loader version for $gameVersion")
                val listener = object : ModloaderDownloadListener {
                    override fun onDownloadFinished(downloadedFile: File?) {
                        runOnUiThread {
                            val versionId = "fabric-loader-$loaderVersion-$gameVersion"
                            val entry = LauncherProfiles.mainProfileJson.profiles.entries.firstOrNull { it.value.lastVersionId == versionId }
                            if (entry != null) {
                                entry.value.name = profileName
                                entry.value.icon = icon
                                LauncherProfiles.write()
                                selectProfile(entry.key)
                            }
                            Toast.makeText(this@CxWLauncherActivity, "Fabric profile $versionId installed", Toast.LENGTH_LONG).show()
                            refreshPage()
                        }
                    }
                    override fun onDataNotAvailable() = runOnUiThread {
                        Toast.makeText(this@CxWLauncherActivity, "Fabric version list unavailable for $gameVersion", Toast.LENGTH_LONG).show()
                    }
                    override fun onDownloadError(error: Exception) = runOnUiThread {
                        Toast.makeText(this@CxWLauncherActivity, "Fabric install failed: ${error.message}", Toast.LENGTH_LONG).show()
                    }
                }
                FabriclikeDownloadTask(listener, FabriclikeUtils.FABRIC_UTILS, gameVersion, loaderVersion, true).run()
            } catch (error: Exception) {
                runOnUiThread { Toast.makeText(this, "Fabric install failed: ${error.message}", Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    private fun installForge(gameVersion: String, profileName: String, icon: String) {
        Toast.makeText(this, "Finding Forge installer for Minecraft $gameVersion…", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val forgeVersion = ForgeUtils.downloadForgeVersions()
                    ?.firstOrNull { it.startsWith("$gameVersion-") }
                    ?: throw IllegalStateException("Forge has no installer for $gameVersion")
                val listener = object : ModloaderDownloadListener {
                    override fun onDownloadFinished(downloadedFile: File?) {
                        if (downloadedFile == null) return
                        runOnUiThread {
                            pendingForgeInstall = PendingForgeInstall(gameVersion, forgeVersion, profileName, icon)
                            val intent = Intent(this@CxWLauncherActivity, JavaGUILauncherActivity::class.java)
                            ForgeUtils.addAutoInstallArgs(intent, downloadedFile, true)
                            startActivity(intent)
                        }
                    }
                    override fun onDataNotAvailable() = runOnUiThread {
                        Toast.makeText(this@CxWLauncherActivity, "Forge installer unavailable for $gameVersion", Toast.LENGTH_LONG).show()
                    }
                    override fun onDownloadError(error: Exception) = runOnUiThread {
                        Toast.makeText(this@CxWLauncherActivity, "Forge download failed: ${error.message}", Toast.LENGTH_LONG).show()
                    }
                }
                ForgeDownloadTask(listener, forgeVersion).run()
            } catch (error: Exception) {
                runOnUiThread { Toast.makeText(this, "Forge install failed: ${error.message}", Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    private fun applyPendingForgeProfile() {
        val pending = pendingForgeInstall ?: return
        try { LauncherProfiles.load() } catch (_: Exception) { return }
        val loaderVersion = pending.forgeVersion.substringAfter("${pending.gameVersion}-", "")
        val entry = LauncherProfiles.mainProfileJson.profiles.entries.firstOrNull { (_, profile) ->
            val installedId = profile.lastVersionId.orEmpty()
            installedId.startsWith("${pending.gameVersion}-forge-") &&
                (loaderVersion.isBlank() || installedId.endsWith(loaderVersion))
        } ?: return
        entry.value.name = pending.profileName
        entry.value.icon = pending.icon
        LauncherProfiles.write()
        selectProfile(entry.key)
        pendingForgeInstall = null
        if (::pageBody.isInitialized) refreshPage()
    }

    private fun importResourcePack(uri: Uri) {
        val name = queryDisplayName(uri) ?: "resource-pack.zip"
        if (!name.endsWith(".zip", true) && !name.endsWith(".mcpack", true)) {
            Toast.makeText(this, "Pilih file .zip atau .mcpack", Toast.LENGTH_LONG).show()
            return
        }
        val dir = File(activeGameDir(), "resourcepacks").apply { mkdirs() }
        try {
            contentResolver.openInputStream(uri)?.use { input -> File(dir, name).outputStream().use(input::copyTo) }
            Toast.makeText(this, "$name ditambahkan", Toast.LENGTH_LONG).show()
            refreshPage()
        } catch (error: Exception) {
            Toast.makeText(this, "Gagal mengimpor: ${error.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun queryDisplayName(uri: Uri): String? = try {
        contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    } catch (_: Exception) { null }

    private fun openGameFolder(profile: MinecraftProfile) = openFolder(Tools.getGameDirPath(profile))
    private fun activeGameDir(): File = currentProfile()?.let { Tools.getGameDirPath(it) } ?: File(Tools.DIR_GAME_NEW)
    private fun openFolder(folder: File) {
        folder.mkdirs()
        try { Tools.openPath(this, folder, false) }
        catch (_: Exception) { Toast.makeText(this, "Folder game: ${folder.absolutePath}", Toast.LENGTH_LONG).show() }
    }

    private fun inspectBedrock(): BedrockStatus {
        val pm = packageManager
        val info: PackageInfo = try {
            if (Build.VERSION.SDK_INT >= 33) pm.getPackageInfo("com.mojang.minecraftpe", android.content.pm.PackageManager.PackageInfoFlags.of(0))
            else @Suppress("DEPRECATION") pm.getPackageInfo("com.mojang.minecraftpe", 0)
        } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
            return BedrockStatus(false, "", null, false)
        }
        val installer = try {
            if (Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo("com.mojang.minecraftpe").installingPackageName
            else @Suppress("DEPRECATION") pm.getInstallerPackageName("com.mojang.minecraftpe")
        } catch (_: Exception) { null }
        val version = info.versionName?.takeIf { it.isNotBlank() }
            ?: if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toString() else @Suppress("DEPRECATION") info.versionCode.toString()
        return BedrockStatus(true, version, installer, installer == "com.android.vending")
    }

    private fun openBedrock() {
        val intent = packageManager.getLaunchIntentForPackage("com.mojang.minecraftpe")
        if (intent != null) startActivity(intent) else openBedrockStore()
    }

    private fun openBedrockStore() {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.mojang.minecraftpe"))) }
        catch (_: ActivityNotFoundException) { openUrl("https://play.google.com/store/apps/details?id=com.mojang.minecraftpe") }
    }

    private fun openVideo() = startActivity(Intent(this, CxWVideoActivity::class.java))
    private fun openUrl(url: String) { try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) {} }

    private fun showAbout() {
        AlertDialog.Builder(this).setTitle("About CxW Launcher")
            .setMessage("Developer\nCoCo X Who?\n\nTikTok & YouTube: @cocoxwho\nEmail: cocoxwho@gmail.com\n\nVersion ${BuildConfig.VERSION_NAME}")
            .setPositiveButton("Close", null)
            .setNeutralButton("Email") { _, _ -> openUrl("mailto:cocoxwho@gmail.com") }
            .show()
    }

    private fun infoCard(title: String, description: String, action: String, accent: Int = pageAccent(), onClick: () -> Unit) {
        pageBody.addView(infoCardView(title, description), margins(bottom = 10))
        pageBody.addView(actionButton(action, accent, onClick))
    }

    private fun infoCardView(title: String, description: String): View = cardLayout().apply {
        addView(label(title, 12, pageAccent(), true))
        addView(label(description, 13, subtle).apply { setPadding(0, dp(7), 0, 0) })
    }

    private fun infoHeader(title: String, description: String) {
        pageBody.addView(label(title, 16, text, true), margins(bottom = 6))
        pageBody.addView(label(description, 12, subtle), margins(bottom = 12))
    }

    private fun heroCard(title: String, description: String): View = cardLayout().apply {
        addView(label(title, 11, pageAccent(), true))
        addView(label(description, 20, text, true).apply { setPadding(0, dp(5), 0, dp(3)) })
    }

    private fun gameCard(title: String, subtitle: String, accent: Int, onClick: () -> Unit): View = cardLayout(horizontal = true).apply {
        addView(ImageView(this@CxWLauncherActivity).apply {
            val id = when (title) {
                "Minecraft: Java Edition", "Minecraft for Windows" -> resources.getIdentifier("cxw_grass_block", "drawable", packageName)
                else -> resources.getIdentifier("block_12", "drawable", packageName)
            }
            if (id != 0) setImageResource(id)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, LinearLayout.LayoutParams(dp(42), dp(42)))
        val copy = LinearLayout(this@CxWLauncherActivity).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0) }
        copy.addView(label(title, 14, text, true))
        copy.addView(label(subtitle, 12, subtle).apply { setPadding(0, dp(3), 0, 0) })
        addView(copy, LinearLayout.LayoutParams(0, -2, 1f))
        addView(label("›", 22, accent, true))
        setOnClickListener { onClick() }
    }

    private fun imageNewsCard(title: String, detail: String, accent: Int, onClick: () -> Unit): View = cardLayout().apply {
        val gameIcon = when {
            title.contains("Bedrock", true) -> "cxw_nav_windows"
            title.contains("Dungeons", true) -> "cxw_nav_dungeons"
            title.contains("Legends", true) -> "cxw_nav_legends"
            else -> "cxw_grass_block"
        }
        val iconId = resources.getIdentifier(gameIcon, "drawable", packageName)
        if (iconId != 0) addView(ImageView(this@CxWLauncherActivity).apply {
            setImageResource(iconId)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, LinearLayout.LayoutParams(dp(42), dp(42)))
        addView(label("MINECRAFT NEWS", 10, accent, true), margins(top = 8))
        addView(label(title, 15, text, true).apply { setPadding(0, dp(6), 0, dp(3)) })
        addView(label(detail, 12, subtle))
        setOnClickListener { onClick() }
    }

    private fun fileCard(name: String, detail: String): View = cardLayout(horizontal = true).apply {
        addView(label("▣", 18, pageAccent(), true))
        addView(label(name, 13, text, true).apply { setPadding(dp(10), 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f))
        addView(label(detail, 11, subtle))
    }

    private fun cardLayout(horizontal: Boolean = false) = LinearLayout(this).apply {
        orientation = if (horizontal) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        gravity = if (horizontal) Gravity.CENTER_VERTICAL else Gravity.START
        setPadding(dp(14), dp(13), dp(14), dp(13))
        background = box(card, Color.rgb(61, 61, 61), radius = 0)
    }

    private fun actionButton(title: String, accent: Int, onClick: () -> Unit): TextView = label(title, 14, Color.WHITE, true).apply {
        gravity = Gravity.CENTER
        minHeight = dp(42)
        setPadding(dp(12), dp(9), dp(12), dp(9))
        background = box(accent, if (accent == green) greenDark else accent.darker(), 1, 0)
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

    private fun smallButton(title: String, onClick: () -> Unit): TextView = label(title, 11, text, true).apply {
        gravity = Gravity.CENTER
        setPadding(dp(6), dp(9), dp(6), dp(9))
        background = box(card, Color.rgb(64, 64, 64))
        setOnClickListener { onClick() }
    }

    private fun profileIcon(icon: String?): ImageView = ImageView(this).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
        setPadding(dp(3), dp(3), dp(3), dp(3))
        setImageDrawable(iconDrawable(icon))
        background = box(Color.rgb(34, 34, 34), Color.rgb(72, 72, 72))
    }

    private fun iconDrawable(icon: String?): android.graphics.drawable.Drawable? {
        if (!icon.isNullOrBlank() && icon.startsWith("data:")) {
            try {
                val encoded = icon.substringAfter(',')
                val bytes = android.util.Base64.decode(encoded, android.util.Base64.DEFAULT)
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (bitmap != null) return android.graphics.drawable.BitmapDrawable(resources, bitmap)
            } catch (_: Exception) { }
        }
        val id = resources.getIdentifier("cxw_grass_block", "drawable", packageName)
        return if (id != 0) getDrawable(id) else null
    }

    private fun iconData(source: Bitmap): String {
        val scaled = Bitmap.createScaledBitmap(source, 32, 32, false)
        val bytes = ByteArrayOutputStream().use { output ->
            scaled.compress(Bitmap.CompressFormat.PNG, 100, output)
            output.toByteArray()
        }
        if (scaled !== source) scaled.recycle()
        return "data:image/png;base64," + android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
    }

    private fun box(fill: Int, stroke: Int, width: Int = 1, radius: Int = 0): GradientDrawable = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
        if (width > 0) setStroke(dp(width), stroke)
    }

    private fun label(value: String, size: Int, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    }

    private fun margins(top: Int = 0, bottom: Int = 0) = LinearLayout.LayoutParams(-1, -2).apply {
        topMargin = dp(top); bottomMargin = dp(bottom)
    }

    private fun weightParams() = LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(5) }
    private fun pageAccent() = when (selectedPage) {
        3, 4 -> gold
        5 -> blue
        else -> green
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun Int.darker() = Color.rgb((Color.red(this) * 0.7).toInt(), (Color.green(this) * 0.7).toInt(), (Color.blue(this) * 0.7).toInt())

    private data class BedrockStatus(val installed: Boolean, val version: String, val installer: String?, val playStoreInstalled: Boolean)
    private data class PendingForgeInstall(val gameVersion: String, val forgeVersion: String, val profileName: String, val icon: String)
}
