package ru.kivi.dom

import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.net.Inet4Address
import java.net.NetworkInterface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private val io: ExecutorService = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())

    private lateinit var tabHome: TextView
    private lateinit var tabApps: TextView
    private lateinit var clockText: TextView
    private lateinit var dateText: TextView
    private lateinit var homeScroll: ScrollView
    private lateinit var grid: RecyclerView

    private lateinit var favRow: RecyclerView
    private lateinit var favAdapter: CardAdapter
    private lateinit var gridAdapter: CardAdapter

    private lateinit var store: FavoritesStore
    private lateinit var metrics: Metrics
    private lateinit var netText: TextView
    private lateinit var vpnText: TextView

    private var seconds = 0
    private var lastVpnLabel: String? = null
    private var favorites: MutableList<String> = mutableListOf()
    private var allApps: List<AppEntry> = emptyList()
    private val byKey = HashMap<String, AppEntry>()
    private var tabIndex = 0
    private var moveModeKey: String? = null

    private val locale = Locale("ru", "RU")
    private val timeFormat = SimpleDateFormat("HH:mm", locale)
    private val dateFormat = SimpleDateFormat("d MMMM, EEEE", locale)

    private val ticker = object : Runnable {
        override fun run() {
            seconds++
            if (seconds % 5 == 0) updateNetworkInfo()
            if (seconds % 30 == 0) updateClock()
            ui.postDelayed(this, 1_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Стартовый фокус держим на невидимом контейнере страниц: так при запуске
        // нет мигания «поиск → карточка». На карточку перейдём после загрузки данных.
        findViewById<View>(R.id.pages).requestFocus()

        window.decorView.viewTreeObserver.addOnGlobalFocusChangeListener { old, new ->
            Log.d(TAG, "focus: " + name(old) + " -> " + name(new))
        }

        store = FavoritesStore(this)
        metrics = Metrics(this)
        favorites = store.load()

        tabHome = findViewById(R.id.tabHome)
        tabApps = findViewById(R.id.tabApps)
        clockText = findViewById(R.id.clockText)
        dateText = findViewById(R.id.dateText)
        homeScroll = findViewById(R.id.homeScroll)
        grid = findViewById(R.id.appsGrid)
        netText = findViewById(R.id.netText)
        vpnText = findViewById(R.id.vpnText)

        setupTabs()
        setupBarButtons()
        setupPages()

        updateClock()
        updateNetworkInfo()
        ui.postDelayed(ticker, 1_000L)
        loadApps()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (tabIndex != 0) showTab(0)
    }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_PACKAGE_ADDED,
                Intent.ACTION_PACKAGE_REMOVED,
                Intent.ACTION_PACKAGE_REPLACED,
                Intent.ACTION_PACKAGE_CHANGED -> {
                    Log.d(TAG, "пакеты изменились: " + intent.action)
                    loadApps(refocus = false)
                }
            }
        }
    }

    private val networkReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            updateNetworkInfo()
        }
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        registerReceiver(packageReceiver, filter)
        registerReceiver(networkReceiver, IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION))
    }

    override fun onStop() {
        try {
            unregisterReceiver(packageReceiver)
            unregisterReceiver(networkReceiver)
        } catch (t: Throwable) {
            Log.w(TAG, "receiver уже снят", t)
        }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        updateClock()
        if (currentFocus == null) focusCurrentPage()
    }

    override fun onDestroy() {
        ui.removeCallbacks(ticker)
        io.shutdownNow()
        super.onDestroy()
    }

    override fun onBackPressed() {
        // Домашний экран не должен закрываться кнопкой «Назад».
    }

    // ---------------------------------------------------------------- UI

    private fun setupTabs() {
        tabHome.isSelected = true
        tabHome.setOnClickListener { showTab(0) }
        tabApps.setOnClickListener { showTab(1) }
    }

    private fun setupBarButtons() {
        findViewById<View>(R.id.settingsButton).setOnClickListener { openSettings() }
        findViewById<View>(R.id.searchButton).setOnClickListener { openSearch() }
    }

    private fun setupPages() {
        val homeList = findViewById<LinearLayout>(R.id.homeList)

        favAdapter = CardAdapter(
            metrics = metrics,
            withAdd = true,
            onClick = { launch(it) },
            onLongClick = { showFavoriteActions(it) },
            onAdd = { openPicker() }
        )
        favRow = addRowSection(homeList, R.string.row_favorites, favAdapter)

        gridAdapter = CardAdapter(
            metrics = metrics,
            withAdd = false,
            onClick = { launch(it) },
            onLongClick = {},
            onAdd = {}
        )

        Log.d(
            TAG,
            "метрики: карточка ${metrics.cardWidth}x${metrics.cardHeight}, баннер ${metrics.bannerHeight}, колонок ${metrics.columns}"
        )
        grid.layoutManager = SmoothGridLayoutManager(this, metrics.columns)
        grid.adapter = gridAdapter
        grid.itemAnimator = null
    }

    private fun addRowSection(parent: LinearLayout, titleRes: Int, adapter: CardAdapter): RecyclerView {
        val section = layoutInflater.inflate(R.layout.row_section, parent, false)
        section.findViewById<TextView>(R.id.sectionTitle).setText(titleRes)

        val list = section.findViewById<RecyclerView>(R.id.sectionList)
        list.layoutManager = SmoothLinearLayoutManager(this)
        list.adapter = adapter
        list.itemAnimator = null

        parent.addView(section)
        return list
    }

    /**
     * Главная повторяет сток: только ряд «Любимые приложения».
     * Пустое место внизу оставлено намеренно — заполнять его нечем,
     * а рекомендации и магазин мы принципиально не тащим.
     */
    private fun name(view: View?): String = when {
        view == null -> "null"
        view is AppCardView -> "card[" + view.boundLabel + "]"
        view.id == R.id.searchButton -> "search"
        view.id == R.id.tabHome -> "tabHome"
        view.id == R.id.tabApps -> "tabApps"
        view.id == R.id.settingsButton -> "settings"
        view.id == R.id.pages -> "pages"
        else -> view.javaClass.simpleName
    }

    private fun showTab(index: Int) {
        if (tabIndex == index) {
            focusCurrentPage()
            return
        }
        tabIndex = index
        Log.d(TAG, "вкладка=$index")
        tabHome.isSelected = index == 0
        tabApps.isSelected = index == 1

        // Мягкий кроссфейд вместо мгновенного переключения.
        if (index == 0) {
            grid.animate().cancel()
            grid.visibility = View.GONE
            homeScroll.alpha = 0f
            homeScroll.visibility = View.VISIBLE
            homeScroll.animate().alpha(1f).setDuration(160L)
                .setInterpolator(DecelerateInterpolator()).start()
        } else {
            homeScroll.animate().cancel()
            homeScroll.visibility = View.GONE
            grid.alpha = 0f
            grid.visibility = View.VISIBLE
            grid.animate().alpha(1f).setDuration(160L)
                .setInterpolator(DecelerateInterpolator()).start()
        }

        focusCurrentPage()
    }

    private fun focusCurrentPage() {
        if (tabIndex == 0) {
            if (favAdapter.itemCount > 0) focusCard(favRow, 0) else tabHome.requestFocus()
        } else {
            if (gridAdapter.itemCount > 0) focusCard(grid, 0) else tabHome.requestFocus()
        }
    }

    private fun focusCard(row: RecyclerView, position: Int) {
        row.post {
            row.scrollToPosition(position)
            row.post {
                val holder = row.findViewHolderForAdapterPosition(position)
                if (holder != null) holder.itemView.requestFocus() else row.requestFocus()
            }
        }
    }

    // ------------------------------------------------------------- данные

    private fun loadApps(refocus: Boolean = true) {
        io.execute {
            val apps = try {
                AppRepository.load(this)
            } catch (t: Throwable) {
                Log.w(TAG, "Не удалось прочитать список приложений", t)
                emptyList()
            }
            ui.post {
                allApps = apps
                byKey.clear()
                for (app in apps) byKey[app.key] = app

                Log.d(TAG, "Приложений: " + apps.size + " -> " + apps.joinToString(", ") { it.label })

                if (favorites.isEmpty() && apps.isNotEmpty()) {
                    favorites = apps.take(DEFAULT_FAVORITES).map { it.key }.toMutableList()
                    store.save(favorites)
                }

                rebuild()
                if (refocus) focusCurrentPage()
            }
        }
    }

    private fun rebuild() {
        val favApps = favorites.mapNotNull { byKey[it] }
        favAdapter.submit(favApps)
        gridAdapter.submit(allApps)
    }

    // --------------------------------------------------------- действия

    private fun launch(entry: AppEntry) {
        try {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                component = entry.component
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            }
            startActivity(intent)
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        } catch (t: Throwable) {
            Log.w(TAG, "Не удалось запустить " + entry.key, t)
            try {
                startActivity(Intent().apply {
                    component = entry.component
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                })
            } catch (t2: Throwable) {
                Log.w(TAG, "Повторный запуск не удался", t2)
            }
        }
    }

    private fun showFavoriteActions(entry: AppEntry) {
        val options = arrayOf(
            getString(R.string.open),
            getString(R.string.move),
            getString(R.string.remove)
        )
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog)
            .setTitle(entry.label)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> launch(entry)
                    1 -> startMove(entry)
                    2 -> removeFavorite(entry)
                }
            }
            .show()
    }

    /**
     * Режим перестановки: стрелки меняют карточку местами с соседней,
     * OK — закрепить, «Назад» — выйти. То же, что edit mode у стока.
     */
    private fun startMove(entry: AppEntry) {
        moveModeKey = entry.key
        Toast.makeText(this, R.string.move_hint, Toast.LENGTH_LONG).show()
    }

    private fun moveFavorite(from: Int, to: Int) {
        if (from < 0 || to < 0 || from >= favorites.size || to >= favorites.size) return
        val item = favorites.removeAt(from)
        favorites.add(to, item)
        store.save(favorites)
        rebuild()
        focusCard(favRow, to)
        Log.d(TAG, "перестановка $from -> $to: " + favorites.joinToString(", ") { it.substringAfterLast('/') })
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val moving = moveModeKey
        if (moving != null && event.action == KeyEvent.ACTION_DOWN) {
            val index = favorites.indexOf(moving)
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    if (index > 0) moveFavorite(index, index - 1)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (index in 0 until favorites.size - 1) moveFavorite(index, index + 1)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                    moveModeKey = null
                    Toast.makeText(this, R.string.done, Toast.LENGTH_SHORT).show()
                    return true
                }
                KeyEvent.KEYCODE_BACK -> {
                    moveModeKey = null
                    Toast.makeText(this, R.string.canceled, Toast.LENGTH_SHORT).show()
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun removeFavorite(entry: AppEntry) {
        val index = favorites.indexOf(entry.key)
        if (index < 0) return
        favorites.removeAt(index)
        store.save(favorites)
        rebuild()

        val target = index.coerceAtMost(favAdapter.itemCount - 1)
        if (target >= 0) focusCard(favRow, target) else tabHome.requestFocus()
    }

    private fun addFavorite(entry: AppEntry) {
        if (!favorites.contains(entry.key)) {
            favorites.add(entry.key)
            store.save(favorites)
        }
        rebuild()
        focusCard(favRow, favorites.size - 1)
    }

    private fun openPicker() {
        if (allApps.isEmpty()) return
        PickerDialog(this, allApps) { addFavorite(it) }.show()
    }

    private fun openSearch() {
        if (allApps.isEmpty()) return
        SearchDialog(this, allApps) { launch(it) }.show()
    }

    private fun openSettings() {
        try {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        } catch (t: Throwable) {
            Log.w(TAG, "Настройки недоступны", t)
        }
    }

    private fun updateNetworkInfo() {
        try {
            fillNetworkInfo()
        } catch (t: Throwable) {
            // Лаунчер не должен падать из-за строки состояния.
            Log.w(TAG, "не удалось получить сетевые данные", t)
            netText.text = "сеть: н/д"
        }
    }

    private fun fillNetworkInfo() {
        val cm = getSystemService(ConnectivityManager::class.java)
        val capabilities = cm?.let { it.getNetworkCapabilities(it.activeNetwork) }

        val transport = when {
            capabilities == null -> "нет сети"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Моб."
            else -> "сеть"
        }

        val ssid = readSsid()
        val ip = try {
            cm?.let { it.getLinkProperties(it.activeNetwork) }?.linkAddresses
                ?.firstOrNull { it.address is Inet4Address }?.address?.hostAddress
        } catch (t: Throwable) {
            null
        }

        netText.text = buildString {
            append(transport)
            if (ssid != null) append(" · ").append(ssid)
            if (ip != null) append(" · ").append(ip)
        }

        val vpn = detectVpn()
        val vpnLabel = if (vpn != null) {
            if (vpn.iface != null) vpn.label + " · " + vpn.iface else vpn.label + " вкл"
        } else {
            installedVpnLabel() + " выкл"
        }
        if (vpnLabel != lastVpnLabel) {
            Log.d(TAG, "состояние VPN: $vpnLabel")
            lastVpnLabel = vpnLabel
        }
        vpnText.text = vpnLabel
        vpnText.setTextColor(
            if (vpn != null) getColor(R.color.vpn_on) else getColor(R.color.vpn_off)
        )
    }

    /** Имя Wi-Fi сети. Без разрешения на геолокацию система отдаёт заглушку. */
    private fun readSsid(): String? {
        return try {
            val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val raw = wifi?.connectionInfo?.ssid
            val clean = raw?.trim()?.removeSurrounding("\"")
            if (clean.isNullOrEmpty() || clean == "<unknown ssid>" || clean == "0x") null else clean
        } catch (t: Throwable) {
            null
        }
    }

    private class VpnState(val label: String, val iface: String?)

    /**
     * Главный признак включённого туннеля — транспорт VPN у сети.
     * Имя интерфейса — только украшение; если транспорта нет, но интерфейс
     * tun есть, тоже считаем туннель поднятым.
     */
    private fun detectVpn(): VpnState? {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return null
        return try {
            for (network in cm.allNetworks) {
                val caps = cm.getNetworkCapabilities(network) ?: continue
                if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
                val uid = caps.ownerUid
                val iface = try {
                    cm.getLinkProperties(network)?.interfaceName
                } catch (t: Throwable) {
                    null
                }
                Log.d(TAG, "VPN: транспорт найден, uid=$uid, интерфейс=$iface")
                return VpnState(labelForUid(uid), iface)
            }

            val iface = vpnInterfaceName()
            if (iface != null) {
                Log.d(TAG, "VPN: интерфейс без транспорта — $iface")
                return VpnState(installedVpnLabel(), iface)
            }
            null
        } catch (t: Throwable) {
            Log.w(TAG, "VPN: ошибка определения", t)
            null
        }
    }

    private fun labelForUid(uid: Int): String {
        return try {
            val pkg = packageManager.getPackagesForUid(uid)?.firstOrNull()
            if (pkg != null) {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
            } else {
                "VPN"
            }
        } catch (t: Throwable) {
            "VPN"
        }
    }

    /** Название установленного VPN-клиента — для состояния «выкл». */
    private fun installedVpnLabel(): String {
        return try {
            val info = packageManager.getApplicationInfo("org.amnezia.awg", 0)
            packageManager.getApplicationLabel(info).toString()
        } catch (t: Throwable) {
            "VPN"
        }
    }

    /** Включённый туннель AmneziaWG поднимает интерфейс tun, wg или awg с IPv4-адресом. */
    private fun vpnInterfaceName(): String? {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            for (nif in interfaces) {
                if (!nif.isUp || nif.isLoopback) continue
                val name = nif.name ?: continue
                val looksVpn = name.startsWith("tun") ||
                    name.startsWith("wg") ||
                    name.startsWith("awg") ||
                    name.startsWith("ppp") ||
                    name.startsWith("utun")
                if (!looksVpn) continue
                if (nif.interfaceAddresses.any { it.address is Inet4Address }) return name
            }
            null
        } catch (t: Throwable) {
            null
        }
    }

    private fun updateClock() {        val now = Date()
        clockText.text = timeFormat.format(now)
        val raw = dateFormat.format(now)
        dateText.text = raw.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(locale) else ch.toString()
        }
    }

    private companion object {
        const val TAG = "KiviDom"
        const val DEFAULT_FAVORITES = 12
    }
}
