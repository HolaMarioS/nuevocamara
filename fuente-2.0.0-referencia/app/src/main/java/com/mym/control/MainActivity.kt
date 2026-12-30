package com.mym.control

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : Activity() {
    private lateinit var root: FrameLayout
    private lateinit var mainView: LinearLayout
    private lateinit var licenseView: LinearLayout
    private lateinit var fsOverlay: FrameLayout
    private var decoder: VideoDecoder? = null
    private var mainBuilt = false
    private val handler = Handler(Looper.getMainLooper())

    // Header
    private lateinit var headerPill: TextView
    private lateinit var headerState: TextView
    private lateinit var headerDevice: TextView

    // Tabs
    private lateinit var tabContent: FrameLayout
    private lateinit var visorScroll: ScrollView
    private lateinit var conexionesScroll: ScrollView
    private lateinit var puenteScroll: ScrollView
    private lateinit var apiScroll: ScrollView
    private lateinit var navItems: Array<LinearLayout>
    private lateinit var navIcons: Array<TextView>
    private lateinit var navLabels: Array<TextView>
    private var currentTab = 0

    // License
    private lateinit var etLicUser: EditText
    private lateinit var etLicPass: EditText
    private lateinit var tvLicError: TextView

    // Connection fields
    private lateinit var etIp: EditText
    private lateinit var etSsid: EditText
    private lateinit var etApPass: EditText
    private lateinit var etManualKey: EditText
    private lateinit var etLabelPass: EditText
    private lateinit var etUserKey: EditText
    private lateinit var etKey: EditText
    private lateinit var etFtpHost: EditText
    private lateinit var etFtpPort: EditText
    private lateinit var etFtpUser: EditText
    private lateinit var etFtpPass: EditText
    private lateinit var etFtpExtraPath: EditText
    private lateinit var cbFtpEnabled: CheckBox
    private lateinit var cbFtpCommon: CheckBox
    private lateinit var etPort: EditText
    private lateinit var cbConnectAp: CheckBox
    private lateinit var cbReconnect: CheckBox
    private lateinit var btnConnect: Button
    private lateinit var btnDisconnect: Button
    private lateinit var btnWifi: Button
    private lateinit var btnBle: Button

    // Visor
    private lateinit var ivThumb: ImageView
    private lateinit var tvThumbPlaceholder: TextView
    private lateinit var tvVisorName: TextView
    private lateinit var tvVisorStats: TextView
    private lateinit var tvVisorStatus: TextView
    private lateinit var btnOpenViewer: Button
    private lateinit var btnVisorConnect: Button
    private lateinit var btnVisorSnapshot: Button
    private lateinit var visorList: LinearLayout
    private var visorListSignature = ""
    private val thumbBusy = AtomicBoolean(false)
    @Volatile private var thumbnailBytes: ByteArray? = null
    private var lastThumbAt = 0L

    // Bridge
    private lateinit var etHomeSsid: EditText
    private lateinit var etHomePass: EditText
    private lateinit var etBindKey: EditText
    private lateinit var cbReturnHome: CheckBox
    private lateinit var cbAllowTnp: CheckBox
    private lateinit var btnBridge: Button
    private lateinit var btnScanCams: Button
    private lateinit var tvBridgeStatus: TextView
    private lateinit var bridgeList: LinearLayout
    private var bridgeListSignature = ""

    // BLE wake
    private lateinit var btnBleScan: Button
    private lateinit var tvBleStatus: TextView
    private var bleAddress = ""
    private lateinit var bleList: LinearLayout
    private var bleDevices: List<BleProvisioner.BleDevice> = emptyList()
    private var bleListSignature = ""
    private lateinit var btnWakeBle: Button

    // API / diagnostics
    private lateinit var tvApiUrl: TextView
    private lateinit var tvApiKey: TextView
    private lateinit var btnShowKey: Button
    private lateinit var btnCopyUrl: Button
    private lateinit var btnCopyKey: Button
    private lateinit var btnRegen: Button
    private lateinit var etCustomKey: EditText
    private lateinit var btnSaveKey: Button
    private lateinit var tvDiag: TextView
    private lateinit var tvSteps: TextView
    private lateinit var tvLogs: TextView
    private lateinit var logsScroll: ScrollView
    private lateinit var btnDiag: Button
    private var showKey = false
    private var lastLogsHash = 0
    private var lastDiagAt = 0L

    // Fullscreen viewer
    private lateinit var fsSurface: SurfaceView
    private lateinit var tvFsTitle: TextView
    private lateinit var tvFsStats: TextView
    private lateinit var btnFsClose: Button
    private lateinit var joystick: JoystickView
    private lateinit var zoomJoystick: ZoomJoystickView
    private lateinit var tvZoom: TextView
    private lateinit var btnFsPhoto: Button
    private var fullscreenOpen = false
    private var fsReady = false

    // Misc
    private var nightModeIndex = 2
    private var ledOn = true
    private var flipped = false
    private var tracking = false
    private var pendingConnect = false
    private var pendingWifiScan = false
    private var pendingBleScan = false
    private var pendingOpenViewer = false

    private val pollRunnable = object : Runnable {
        override fun run() {
            if (mainBuilt) refreshUi()
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Engine.init(applicationContext)
        root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        setContentView(root)
        buildLicenseView()
        if (LicenseManager.isActivated(this)) {
            enterMain()
        } else {
            showLicense()
        }
    }

    // ------------------------------------------------------------------ License

    private fun buildLicenseView() {
        licenseView = LinearLayout(this)
        licenseView.orientation = LinearLayout.VERTICAL
        licenseView.gravity = Gravity.CENTER_HORIZONTAL
        licenseView.setPadding(dp(24), dp(40), dp(24), dp(24))
        val grad = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#071E28"), Color.parseColor("#0B5C6B")))
        licenseView.background = grad

        val icon = ImageView(this)
        icon.setImageResource(R.mipmap.ic_launcher)
        val ilp = LinearLayout.LayoutParams(dp(96), dp(96))
        licenseView.addView(icon, ilp)

        val title = TextView(this)
        title.text = "CamaraFull"
        title.textSize = 30f
        title.setTextColor(Color.WHITE)
        title.setTypeface(Typeface.DEFAULT_BOLD)
        title.gravity = Gravity.CENTER
        title.setPadding(0, dp(14), 0, 0)
        licenseView.addView(title)

        val sub = TextView(this)
        sub.text = "MyM · Control local de cámaras YI IoT"
        sub.textSize = 13f
        sub.setTextColor(Color.parseColor("#B9DED8"))
        sub.gravity = Gravity.CENTER
        sub.setPadding(0, dp(4), 0, dp(26))
        licenseView.addView(sub)

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = Ui.rounded(Color.parseColor("#F5FBFA"), 18, this)
        card.setPadding(dp(18), dp(18), dp(18), dp(18))
        val clp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        licenseView.addView(card, clp)

        val cardTitle = TextView(this)
        cardTitle.text = "Licencia de administrador"
        cardTitle.textSize = 18f
        cardTitle.setTextColor(Palette.ACCENT_DARK)
        cardTitle.setTypeface(Typeface.DEFAULT_BOLD)
        card.addView(cardTitle)

        val cardSub = TextView(this)
        cardSub.text = "Introduce las credenciales una sola vez. Se guarda un hash en este teléfono y no se vuelve a pedir. Funciona sin Internet."
        cardSub.textSize = 12f
        cardSub.setTextColor(Palette.MUTED)
        cardSub.setPadding(0, dp(6), 0, dp(12))
        card.addView(cardSub)

        etLicUser = Ui.edit(this, "Usuario administrador", "Mario_Ingeniero")
        Ui.fieldRow(this, card, "USUARIO", etLicUser)
        etLicPass = Ui.edit(this, "Contraseña", "")
        etLicPass.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        etLicPass.setTypeface(Typeface.MONOSPACE)
        Ui.fieldRow(this, card, "CONTRASEÑA", etLicPass)

        val btn = Ui.button(this, "Activar licencia", primary = true)
        val blp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        blp.topMargin = dp(8)
        btn.layoutParams = blp
        card.addView(btn)

        tvLicError = TextView(this)
        tvLicError.textSize = 12f
        tvLicError.setTextColor(Palette.BAD)
        tvLicError.setPadding(0, dp(8), 0, 0)
        tvLicError.gravity = Gravity.CENTER
        card.addView(tvLicError)

        btn.setOnClickListener {
            val u = etLicUser.text.toString()
            val p = etLicPass.text.toString()
            if (LicenseManager.activate(this, u, p)) {
                hideKeyboard(etLicPass)
                enterMain()
                toast("Licencia activada")
            } else {
                tvLicError.text = "Usuario o contraseña incorrectos"
                etLicPass.setText("")
            }
        }

        val footer = TextView(this)
        footer.text = "CamaraFull 2.0.0 · MyM\n100% local · sin nube · minSdk 24"
        footer.textSize = 11.5f
        footer.setTextColor(Color.parseColor("#9CC9C3"))
        footer.gravity = Gravity.CENTER
        footer.setPadding(0, dp(24), 0, 0)
        licenseView.addView(footer)
    }

    private fun showLicense() {
        root.removeAllViews()
        root.addView(licenseView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }

    private fun enterMain() {
        if (mainBuilt) return
        mainBuilt = true
        buildMainView()
        decoder = VideoDecoder { Engine.log(it) }
        Engine.attachDecoder(decoder)
        decoder?.start()
        handler.post(pollRunnable)
        if (Build.VERSION.SDK_INT >= 21) {
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            window.statusBarColor = Color.parseColor("#073B44")
            window.navigationBarColor = Color.WHITE
        }
        selectTab(0)
    }

    // ------------------------------------------------------------------ Main UI

    private fun dp(v: Int): Int = Ui.dp(this, v)

    private fun buildMainView() {
        mainView = LinearLayout(this)
        mainView.orientation = LinearLayout.VERTICAL
        mainView.setBackgroundColor(Palette.BG)

        // Header
        val header = LinearLayout(this)
        header.orientation = LinearLayout.VERTICAL
        header.setPadding(dp(18), dp(12), dp(18), dp(10))
        header.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Palette.HEADER_DARK, Palette.HEADER))
        mainView.addView(header)

        val title = TextView(this)
        title.text = "CamaraFull"
        title.textSize = 23f
        title.setTextColor(Color.WHITE)
        title.setTypeface(Typeface.DEFAULT_BOLD)
        title.letterSpacing = 0.02f
        header.addView(title)

        val subtitle = TextView(this)
        subtitle.text = "MyM · v2.0.0 · Control local YI IoT (PPPP/TNP)"
        subtitle.textSize = 11.5f
        subtitle.setTextColor(Color.parseColor("#B9DED8"))
        header.addView(subtitle)

        val headerRow = LinearLayout(this)
        headerRow.orientation = LinearLayout.HORIZONTAL
        headerRow.gravity = Gravity.CENTER_VERTICAL
        val hlp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        hlp.topMargin = dp(8)
        headerRow.layoutParams = hlp
        headerPill = Ui.pill(this, "DESCONECTADO", Palette.NEUTRAL, Palette.NEUTRAL_BG)
        headerRow.addView(headerPill)
        val spacer = View(this)
        headerRow.addView(spacer, LinearLayout.LayoutParams(0, 1, 1f))
        headerDevice = TextView(this)
        headerDevice.text = "ID ${Engine.camDeviceId}"
        headerDevice.textSize = 10.5f
        headerDevice.setTextColor(Color.parseColor("#B9DED8"))
        headerDevice.setSingleLine(true)
        headerRow.addView(headerDevice)
        header.addView(headerRow)

        headerState = TextView(this)
        headerState.text = "Desconectado"
        headerState.textSize = 11.5f
        headerState.setTextColor(Color.parseColor("#E6FFFB"))
        headerState.setPadding(0, dp(4), 0, 0)
        header.addView(headerState)

        // Tabs content
        tabContent = FrameLayout(this)
        val tclp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        mainView.addView(tabContent, tclp)

        visorScroll = makeScroll(); buildVisorTab(contentOf(visorScroll)); tabContent.addView(visorScroll)
        conexionesScroll = makeScroll(); buildConnectionTab(contentOf(conexionesScroll)); tabContent.addView(conexionesScroll)
        puenteScroll = makeScroll(); buildBridgeTab(contentOf(puenteScroll)); tabContent.addView(puenteScroll)
        apiScroll = makeScroll(); buildApiTab(contentOf(apiScroll)); tabContent.addView(apiScroll)

        // Bottom nav
        val nav = LinearLayout(this)
        nav.orientation = LinearLayout.HORIZONTAL
        nav.setBackgroundColor(Color.WHITE)
        nav.elevation = dp(8).toFloat()
        val nlp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(62))
        mainView.addView(nav, nlp)
        val divider = View(this)
        divider.setBackgroundColor(Palette.LINE)
        // add divider at top of nav via background isn't layered; skip
        val labels = listOf("Visor", "Conexiones", "Puente", "API")
        val icons = listOf("▣", "⚙", "⇄", "☁")
        navItems = Array(4) { LinearLayout(this) }
        navIcons = Array(4) { TextView(this) }
        navLabels = Array(4) { TextView(this) }
        for (i in 0..3) {
            val item = LinearLayout(this)
            item.orientation = LinearLayout.VERTICAL
            item.gravity = Gravity.CENTER
            item.setPadding(0, dp(4), 0, dp(4))
            item.isClickable = true
            item.setOnClickListener { selectTab(i) }
            val ic = TextView(this)
            ic.text = icons[i]
            ic.textSize = 19f
            ic.gravity = Gravity.CENTER
            item.addView(ic)
            val lb = TextView(this)
            lb.text = labels[i]
            lb.textSize = 11f
            lb.gravity = Gravity.CENTER
            item.addView(lb)
            nav.addView(item, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
            navItems[i] = item
            navIcons[i] = ic
            navLabels[i] = lb
        }

        buildFullscreenOverlayIfNeeded()
        root.removeAllViews()
        root.addView(mainView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        root.addView(fsOverlay)
    }

    private fun makeScroll(): ScrollView {
        val s = ScrollView(this)
        s.isFillViewport = true
        s.setBackgroundColor(Palette.BG)
        s.layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        return s
    }

    private fun contentOf(scroll: ScrollView): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.setPadding(dp(14), dp(12), dp(14), dp(18))
        scroll.addView(c)
        return c
    }

    private fun selectTab(index: Int) {
        if (!mainBuilt) return
        currentTab = index
        visorScroll.visibility = if (index == 0) View.VISIBLE else View.GONE
        conexionesScroll.visibility = if (index == 1) View.VISIBLE else View.GONE
        puenteScroll.visibility = if (index == 2) View.VISIBLE else View.GONE
        apiScroll.visibility = if (index == 3) View.VISIBLE else View.GONE
        for (i in 0..3) {
            val selected = i == index
            navIcons[i].setTextColor(if (selected) Palette.ACCENT else Palette.MUTED)
            navLabels[i].setTextColor(if (selected) Palette.ACCENT_DARK else Palette.MUTED)
            navLabels[i].setTypeface(if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT)
            navItems[i].background = if (selected) Ui.rounded(Color.parseColor("#E6F7F4"), 14, this) else null
        }
        if (index == 0) Engine.acquireVideo("visor") else Engine.releaseVideo("visor")
    }

    // ------------------------------------------------------------------ Visor tab

    private fun buildVisorTab(content: LinearLayout) {
        val title = TextView(this)
        title.text = "Visor de cámaras"
        title.textSize = 22f
        title.setTextColor(Palette.INK)
        title.setTypeface(Typeface.DEFAULT_BOLD)
        title.setPadding(dp(2), 0, 0, dp(2))
        content.addView(title)
        content.addView(Ui.label(this, "Toca una cámara para abrir el visor a pantalla completa con joystick PTZ y zoom.", 12f, Palette.MUTED))

        val activeCard = Ui.card(this)
        val clp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        clp.topMargin = dp(10)
        activeCard.layoutParams = clp
        content.addView(activeCard)

        val topRow = LinearLayout(this)
        topRow.orientation = LinearLayout.HORIZONTAL
        topRow.gravity = Gravity.CENTER_VERTICAL
        tvVisorName = TextView(this)
        tvVisorName.text = "Sin cámara conectada"
        tvVisorName.textSize = 17f
        tvVisorName.setTextColor(Palette.ACCENT_DARK)
        tvVisorName.setTypeface(Typeface.DEFAULT_BOLD)
        topRow.addView(tvVisorName, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        tvVisorStatus = Ui.pill(this, "DESCONECTADO", Palette.NEUTRAL, Palette.NEUTRAL_BG)
        topRow.addView(tvVisorStatus)
        activeCard.addView(topRow)

        val thumbFrame = FrameLayout(this)
        thumbFrame.background = Ui.rounded(Color.parseColor("#071E28"), 14, this)
        thumbFrame.clipToOutline = true
        val tflp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(196))
        tflp.topMargin = dp(10)
        thumbFrame.layoutParams = tflp
        ivThumb = ImageView(this)
        ivThumb.scaleType = ImageView.ScaleType.CENTER_CROP
        thumbFrame.addView(ivThumb, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        tvThumbPlaceholder = TextView(this)
        tvThumbPlaceholder.text = "Sin vídeo\nConecta una cámara para ver la miniatura"
        tvThumbPlaceholder.textSize = 13f
        tvThumbPlaceholder.setTextColor(Color.parseColor("#D7F3EF"))
        tvThumbPlaceholder.gravity = Gravity.CENTER
        thumbFrame.addView(tvThumbPlaceholder, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        activeCard.addView(thumbFrame)
        ivThumb.setOnClickListener { openFullscreen() }
        tvThumbPlaceholder.setOnClickListener { openFullscreen() }

        tvVisorStats = Ui.label(this, "Vídeo bajo demanda: se inicia al abrir el visor o una petición API.", 12f, Palette.MUTED)
        tvVisorStats.setPadding(0, dp(8), 0, dp(2))
        activeCard.addView(tvVisorStats)

        val row = Ui.row(this)
        btnOpenViewer = Ui.rowButton(this, "Abrir visor", primary = true, weight = 1.5f)
        btnVisorConnect = Ui.rowButton(this, "Conectar", weight = 1f)
        btnVisorSnapshot = Ui.rowButton(this, "Foto", weight = 0.8f)
        row.addView(btnOpenViewer)
        row.addView(btnVisorConnect)
        row.addView(btnVisorSnapshot)
        activeCard.addView(row)

        btnOpenViewer.setOnClickListener {
            if (Engine.isConnected()) openFullscreen() else {
                toast("Conecta primero una cámara")
                selectTab(1)
            }
        }
        btnVisorConnect.setOnClickListener {
            if (Engine.isConnected()) openFullscreen() else selectTab(1)
        }
        btnVisorSnapshot.setOnClickListener { takeSnapshot() }

        val listCard = Ui.card(this)
        content.addView(listCard)
        listCard.addView(Ui.title(this, "Cámaras vinculadas"))
        visorList = LinearLayout(this)
        visorList.orientation = LinearLayout.VERTICAL
        listCard.addView(visorList)
    }

    private fun refreshVisorList(force: Boolean) {
        val list = CameraStore.load(this)
        val sig = list.joinToString("|") { "${it.id}:${it.name}:${it.status}:${it.ip}:${it.uidHex}" }
        if (!force && sig == visorListSignature) return
        visorListSignature = sig
        visorList.removeAllViews()
        if (list.isEmpty()) {
            val empty = Ui.label(this, "Todavía no hay cámaras guardadas. Conecta la cámara y luego vincúlala al WiFi de casa en la pestaña Puente.", 12f, Palette.MUTED)
            empty.setPadding(0, dp(6), 0, dp(6))
            visorList.addView(empty)
            return
        }
        for (cam in list) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(0, dp(7), 0, dp(7))
            val tv = TextView(this)
            tv.textSize = 12.5f
            tv.setTextColor(Palette.INK)
            val active = if (cam.id == Engine.activeCameraId) "● " else "○ "
            tv.text = active + cam.name + "\n" +
                (cam.uidText.ifBlank { cam.uidHex.take(16) }.ifBlank { "UID pendiente" }) +
                " · " + cam.ip.ifBlank { "sin IP" } + (if (cam.port > 0) ":${cam.port}" else "") + "\n" + cam.status
            row.addView(tv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            val use = Ui.button(this, "Usar", primary = true, small = true)
            use.setOnClickListener { useCamera(cam) }
            row.addView(use)
            val del = Ui.button(this, "Quitar", small = true)
            del.setOnClickListener {
                AlertDialog.Builder(this)
                    .setTitle("Quitar cámara")
                    .setMessage("¿Quitar «${cam.name}» de la lista? No cambia nada en la cámara.")
                    .setPositiveButton("Quitar") { _, _ ->
                        CameraStore.remove(this, cam.id)
                        visorListSignature = ""
                        refreshVisorList(true)
                    }
                    .setNegativeButton("Cancelar", null).show()
            }
            row.addView(del)
            visorList.addView(row)
        }
    }

    private fun useCamera(cam: LinkedCamera) {
        etIp.setText(cam.ip.ifBlank { "192.168.10.1" })
        val home = cam.homeSsid.ifBlank { etHomeSsid?.text?.toString() ?: "" }
        val pass = if (home.isNotBlank() && home == etHomeSsid?.text?.toString()) etHomePass?.text?.toString() ?: "" else Engine.homePassword
        etSsid.setText(home)
        etApPass.setText(pass)
        etManualKey.setText(cam.p2pKey)
        etKey.setText(cam.p2pKey)
        cbConnectAp.isChecked = home.isNotBlank()
        saveFields()
        pendingOpenViewer = true
        toast("Conectando a ${cam.name}…")
        if (!hasLocationPermission()) requestLocationPermission(false) else continueConnectAfterPermission()
    }

    // ------------------------------------------------------------------ Connection tab

    private fun buildConnectionTab(content: LinearLayout) {
        // Card 1: network
        val card1 = Ui.card(this)
        content.addView(card1)
        card1.addView(Ui.title(this, "Conexión"))
        card1.addView(Ui.label(this, "Conecta la WiFi de la cámara o la WiFi de casa, descubre por PPPP UDP 32108, autentica y deja la sesión lista. El vídeo se consume sólo cuando abres el visor o una app usa la API."))
        etIp = Ui.edit(this, "IP de la cámara (192.168.10.1)", Engine.cameraIp)
        Ui.fieldRow(this, card1, "IP LOCAL DE LA CÁMARA", etIp)
        etSsid = Ui.edit(this, "SSID WiFi de la cámara o de casa", Engine.cameraSsid)
        Ui.fieldRow(this, card1, "RED WiFi (AP CAM_… O WiFi DE CASA)", etSsid)
        etApPass = Ui.edit(this, "Contraseña del AP / WiFi", Engine.apPassword)
        Ui.fieldRow(this, card1, "CONTRASEÑA DE LA WiFi AP / ETIQUETA", etApPass)

        val cbRow = Ui.row(this)
        cbConnectAp = CheckBox(this)
        cbConnectAp.text = "Conectar a esta WiFi"
        cbConnectAp.textSize = 12f
        cbConnectAp.setTextColor(Palette.INK)
        cbConnectAp.isChecked = Engine.autoConnectAp
        cbReconnect = CheckBox(this)
        cbReconnect.text = "Reconexión automática"
        cbReconnect.textSize = 12f
        cbReconnect.setTextColor(Palette.INK)
        cbReconnect.isChecked = Engine.autoReconnect
        cbRow.addView(cbConnectAp, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        cbRow.addView(cbReconnect, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        card1.addView(cbRow)

        val row1 = Ui.row(this)
        btnConnect = Ui.rowButton(this, "Conectar automáticamente", primary = true, weight = 2f)
        btnDisconnect = Ui.rowButton(this, "Desconectar", weight = 1f)
        row1.addView(btnConnect); row1.addView(btnDisconnect)
        card1.addView(row1)
        val row2 = Ui.row(this)
        btnWifi = Ui.rowButton(this, "Escanear WiFi", weight = 1f)
        btnBle = Ui.rowButton(this, "Escanear BLE", weight = 1f)
        row2.addView(btnWifi); row2.addView(btnBle)
        card1.addView(row2)
        btnConnect.setOnClickListener {
            hideKeyboard(etKey)
            if (!hasLocationPermission()) requestLocationPermission(false) else continueConnectAfterPermission()
        }
        btnDisconnect.setOnClickListener {
            Engine.disconnect()
            try { stopService(Intent(this, LocalService::class.java)) } catch (_: Throwable) {}
            toast("Desconectado")
        }
        btnWifi.setOnClickListener { if (!hasLocationPermission()) requestLocationPermission(true) else startWifiScan() }
        btnBle.setOnClickListener { startBleScanQuick() }

        // Card 2: authentication
        val card2 = Ui.card(this)
        content.addView(card2)
        card2.addView(Ui.title(this, "Autenticación"))
        card2.addView(Ui.label(this, "Orden: clave P2P manual → claves FTP → clave guardada por UID → device key → user key → contraseña de etiqueta → 12345678. En modo AP la cámara suele aceptar cualquier clave; en WiFi de casa necesita la clave local de 15-16 caracteres."))
        etManualKey = Ui.edit(this, "Clave P2P manual (se prueba primero)", Engine.manualP2pKey)
        Ui.fieldRow(this, card2, "CLAVE P2P MANUAL", etManualKey)
        etLabelPass = Ui.edit(this, "Contraseña de etiqueta (12345678)", Engine.labelPassword)
        Ui.fieldRow(this, card2, "CONTRASEÑA DE ETIQUETA", etLabelPass)
        etUserKey = Ui.edit(this, "User key (opcional)", Engine.userKey)
        Ui.fieldRow(this, card2, "USER KEY", etUserKey)
        etKey = Ui.edit(this, "Device key / clave guardada", Engine.deviceKey)
        Ui.fieldRow(this, card2, "DEVICE KEY / CLAVE GUARDADA", etKey)

        // Card 3: FTP
        val card3 = Ui.card(this)
        content.addView(card3)
        card3.addView(Ui.title(this, "Recuperación por FTP (solo lectura)"))
        val ftpRow1 = Ui.row(this)
        cbFtpEnabled = CheckBox(this)
        cbFtpEnabled.text = "Activar FTP"
        cbFtpEnabled.textSize = 12f
        cbFtpEnabled.setTextColor(Palette.INK)
        cbFtpEnabled.isChecked = Engine.ftpEnabled
        cbFtpCommon = CheckBox(this)
        cbFtpCommon.text = "Probar credenciales comunes"
        cbFtpCommon.textSize = 12f
        cbFtpCommon.setTextColor(Palette.INK)
        cbFtpCommon.isChecked = Engine.ftpTryCommon
        ftpRow1.addView(cbFtpEnabled, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        ftpRow1.addView(cbFtpCommon, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f))
        card3.addView(ftpRow1)
        val ftpRow2 = Ui.row(this)
        etFtpHost = Ui.edit(this, "Host (vacío = IP cámara)", Engine.ftpHost)
        etFtpPort = Ui.edit(this, "Puerto 21", Engine.ftpPort.toString(), numeric = true)
        ftpRow2.addView(etFtpHost, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 2f))
        ftpRow2.addView(etFtpPort, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        card3.addView(ftpRow2)
        val ftpRow3 = Ui.row(this)
        etFtpUser = Ui.edit(this, "Usuario FTP", Engine.ftpUser)
        etFtpPass = Ui.edit(this, "Contraseña FTP", Engine.ftpPass)
        ftpRow3.addView(etFtpUser, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        ftpRow3.addView(etFtpPass, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        card3.addView(ftpRow3)
        etFtpExtraPath = Ui.edit(this, "Ruta FTP extra (opcional)", Engine.ftpExtraPath)
        Ui.fieldRow(this, card3, "RUTA FTP EXTRA", etFtpExtraPath)

        // Card 4: API port
        val card4 = Ui.card(this)
        content.addView(card4)
        card4.addView(Ui.title(this, "Servicio y API"))
        etPort = Ui.edit(this, "Puerto API (8080)", Engine.apiPortPref.toString(), numeric = true)
        Ui.fieldRow(this, card4, "PUERTO DE LA API LOCAL", etPort)
        card4.addView(Ui.label(this, "La API key, URL base, endpoints y diagnóstico están en la pestaña API."))
    }

    // ------------------------------------------------------------------ Bridge / BLE tab

    private fun buildBridgeTab(content: LinearLayout) {
        val card = Ui.card(this)
        content.addView(card)
        card.addView(Ui.title(this, "Puente WiFi seguro"))
        card.addView(Ui.label(this, "1) Valida el WiFi de casa conectando el móvil a esa red (si es 5 GHz o la contraseña falla, no se envía nada a la cámara). 2) Envía las credenciales a la cámara por Bluetooth BLE (protocolo oficial AE00/AE01/AE02). 3) Vuelve al WiFi de casa y espera a que la cámara aparezca. El AP de la cámara no se toca hasta que el WiFi de casa es válido."))
        etHomeSsid = Ui.edit(this, "SSID de tu WiFi de casa (2.4 GHz)", Engine.homeSsid)
        Ui.fieldRow(this, card, "WiFi DE CASA (SSID)", etHomeSsid)
        etHomePass = Ui.edit(this, "Contraseña de tu WiFi de casa", Engine.homePassword)
        Ui.fieldRow(this, card, "CONTRASEÑA DEL WiFi DE CASA", etHomePass)
        etBindKey = Ui.edit(this, "Bind key (opcional)", Engine.bindKey)
        Ui.fieldRow(this, card, "BIND KEY (OPCIONAL)", etBindKey)
        cbReturnHome = CheckBox(this)
        cbReturnHome.text = "Tras vincular, volver al WiFi de casa y buscar la cámara"
        cbReturnHome.textSize = 12f
        cbReturnHome.setTextColor(Palette.INK)
        cbReturnHome.isChecked = Engine.returnHomeAfterProvision
        card.addView(cbReturnHome)
        cbAllowTnp = CheckBox(this)
        cbAllowTnp.text = "Permitir TNP 0x1400 solo como respaldo si BLE falla (experimental)"
        cbAllowTnp.textSize = 11.5f
        cbAllowTnp.setTextColor(Palette.WARN)
        cbAllowTnp.isChecked = false
        card.addView(cbAllowTnp)

        val row = Ui.row(this)
        btnBridge = Ui.rowButton(this, "Validar WiFi y vincular", primary = true, weight = 1.7f)
        btnScanCams = Ui.rowButton(this, "Buscar en mi WiFi", weight = 1f)
        row.addView(btnBridge); row.addView(btnScanCams)
        card.addView(row)
        tvBridgeStatus = Ui.label(this, "Sin cámaras vinculadas todavía.", 12f, Palette.MUTED)
        tvBridgeStatus.setPadding(0, dp(8), 0, dp(4))
        card.addView(tvBridgeStatus)
        val listTitle = Ui.label(this, "CÁMARAS VINCULADAS", 11f, Palette.MUTED)
        listTitle.setPadding(0, dp(6), 0, dp(2))
        card.addView(listTitle)
        bridgeList = LinearLayout(this)
        bridgeList.orientation = LinearLayout.VERTICAL
        card.addView(bridgeList)

        btnBridge.setOnClickListener {
            saveFields()
            hideKeyboard(etBindKey)
            val hs = etHomeSsid.text.toString()
            val hp = etHomePass.text.toString()
            val bk = etBindKey.text.toString()
            val rh = cbReturnHome.isChecked
            val tnp = cbAllowTnp.isChecked
            tvBridgeStatus.text = "Validando WiFi de casa y vinculando cámara…"
            runAsync {
                val result = Engine.provisionCurrentCamera(hs, hp, bk, rh, "", tnp)
                runOnUiThread {
                    tvBridgeStatus.text = result.message
                    refreshBridgeList(force = true)
                    toast(if (result.ok) "Cámara vinculada" else "No se pudo vincular")
                }
            }
        }
        btnScanCams.setOnClickListener {
            saveFields()
            tvBridgeStatus.text = "Buscando cámaras en la WiFi actual…"
            runAsync {
                val r = Engine.scanLinkedCameras()
                runOnUiThread {
                    tvBridgeStatus.text = r.note
                    refreshBridgeList(force = true)
                    refreshVisorList(force = true)
                    toast(r.note)
                }
            }
        }

        // BLE wake card
        val card2 = Ui.card(this)
        content.addView(card2)
        card2.addView(Ui.title(this, "Despertar WiFi por Bluetooth BLE"))
        card2.addView(Ui.label(this, "Si una cámara quedó sólo con Bluetooth (sin WiFi/AP), esta tarjeta la recupera: escanea su anuncio (servicio 0000a201), valida tu WiFi de casa y le envía las credenciales por BLE para que vuelva a conectarse. Usa el mismo SSID/contraseña de arriba."))
        val bleRow = Ui.row(this)
        btnBleScan = Ui.rowButton(this, "Escanear cámaras BLE", weight = 1.2f)
        btnWakeBle = Ui.rowButton(this, "Activar WiFi de la cámara", primary = true, weight = 1.5f)
        bleRow.addView(btnBleScan); bleRow.addView(btnWakeBle)
        card2.addView(bleRow)
        tvBleStatus = Ui.label(this, "Ninguna cámara BLE seleccionada.", 12f, Palette.MUTED)
        tvBleStatus.setPadding(0, dp(8), 0, dp(4))
        card2.addView(tvBleStatus)
        bleList = LinearLayout(this)
        bleList.orientation = LinearLayout.VERTICAL
        card2.addView(bleList)

        btnBleScan.setOnClickListener {
            saveFields()
            if (!hasLocationPermission()) {
                requestLocationPermission(false, true)
            } else {
                doBleScanFromBridge()
            }
        }
        btnWakeBle.setOnClickListener {
            saveFields()
            hideKeyboard(etHomePass)
            if (bleAddress.isEmpty()) {
                toast("Escanea y selecciona primero una cámara BLE")
                return@setOnClickListener
            }
            val hs = etHomeSsid.text.toString()
            val hp = etHomePass.text.toString()
            tvBleStatus.text = "Validando WiFi de casa y despertando la cámara por BLE…"
            runAsync {
                val result = Engine.wakeViaBle(bleAddress, hs, hp, true)
                runOnUiThread {
                    tvBleStatus.text = result.message
                    refreshBridgeList(force = true)
                    refreshVisorList(force = true)
                    toast(if (result.ok) "WiFi de la cámara activado" else "No se pudo activar por BLE")
                }
            }
        }
    }

    private fun doBleScanFromBridge() {
        tvBleStatus.text = "Escaneando Bluetooth BLE (servicio 0000a201)…"
        runAsync {
            val list = BleProvisioner.scan(appContext(), 8000) { Engine.log(it) }
            bleDevices = list
            runOnUiThread {
                bleListSignature = ""
                refreshBleList(true)
                if (list.isEmpty()) tvBleStatus.text = "No se encontró ninguna cámara BLE. Enciende el Bluetooth de la cámara y acércala."
                else tvBleStatus.text = "${list.size} cámara(s) BLE encontrada(s). Toca una para seleccionarla."
            }
        }
    }

    private fun appContext(): Context = applicationContext

    private fun refreshBridgeList(force: Boolean) {
        val list = CameraStore.load(this)
        val sig = list.joinToString("|") { "${it.id}:${it.name}:${it.status}:${it.ip}:${it.uidHex}" }
        if (!force && sig == bridgeListSignature) return
        bridgeListSignature = sig
        bridgeList.removeAllViews()
        if (list.isEmpty()) {
            tvBridgeStatus.text = Engine.provisionStatus.ifBlank { "Sin cámaras vinculadas todavía." }
            return
        }
        if (Engine.provisionStatus.isNotBlank()) tvBridgeStatus.text = Engine.provisionStatus
        for (cam in list) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(0, dp(6), 0, dp(6))
            val tv = TextView(this)
            tv.textSize = 12f
            tv.setTextColor(Palette.INK)
            tv.text = "● " + cam.name + "\n" + (cam.uidText.ifBlank { cam.uidHex.take(16) }) + " · " + cam.ip.ifBlank { "?" } +
                (if (cam.port > 0) ":${cam.port}" else "") + "\n" + cam.status
            row.addView(tv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            val use = Ui.button(this, "Usar", primary = true, small = true)
            use.setOnClickListener { useCamera(cam) }
            row.addView(use)
            val del = Ui.button(this, "Quitar", small = true)
            del.setOnClickListener {
                AlertDialog.Builder(this).setTitle("Quitar cámara")
                    .setMessage("¿Quitar «${cam.name}» de la lista?")
                    .setPositiveButton("Quitar") { _, _ -> CameraStore.remove(this, cam.id); bridgeListSignature = ""; refreshBridgeList(true); refreshVisorList(true) }
                    .setNegativeButton("Cancelar", null).show()
            }
            row.addView(del)
            bridgeList.addView(row)
        }
    }

    private fun refreshBleList(force: Boolean) {
        val sig = bleDevices.joinToString("|") { "${it.address}:${it.name}:${it.rssi}" } + "|" + bleAddress
        if (!force && sig == bleListSignature) return
        bleListSignature = sig
        bleList.removeAllViews()
        for (dev in bleDevices) {
            val selected = dev.address == bleAddress
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(0, dp(5), 0, dp(5))
            val tv = TextView(this)
            tv.textSize = 12f
            tv.setTextColor(if (selected) Palette.ACCENT_DARK else Palette.INK)
            tv.setTypeface(if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT)
            tv.text = (if (selected) "● " else "○ ") + dev.name + " · ${dev.address} · ${dev.rssi} dBm"
            row.addView(tv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            val sel = Ui.button(this, if (selected) "Seleccionada" else "Seleccionar", primary = selected, small = true)
            sel.setOnClickListener {
                bleAddress = dev.address
                tvBleStatus.text = "Seleccionada: ${dev.name} (${dev.address}). Escribe el WiFi de casa y pulsa «Activar WiFi de la cámara»."
                bleListSignature = ""
                refreshBleList(true)
            }
            row.addView(sel)
            bleList.addView(row)
        }
    }

    // ------------------------------------------------------------------ API / diagnostics tab

    private fun buildApiTab(content: LinearLayout) {
        val card = Ui.card(this)
        content.addView(card)
        card.addView(Ui.title(this, "API local para tu app en la nube"))
        card.addView(Ui.label(this, "La app en la nube puede consultar estado y controlar la cámara con la API key. El vídeo se activa sólo cuando un cliente pide snapshot/stream o el visor está abierto; así ahorras datos móviles."))
        tvApiUrl = TextView(this)
        tvApiUrl.text = "API detenida"
        tvApiUrl.textSize = 14f
        tvApiUrl.setTextColor(Palette.ACCENT_DARK)
        tvApiUrl.setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
        tvApiUrl.setTextIsSelectable(true)
        tvApiUrl.setPadding(0, dp(4), 0, dp(8))
        card.addView(tvApiUrl)
        card.addView(Ui.label(this, "API KEY · cabecera X-API-Key o Authorization: Bearer <clave>"))
        tvApiKey = TextView(this)
        tvApiKey.textSize = 12f
        tvApiKey.setTextColor(Palette.INK)
        tvApiKey.setTypeface(Typeface.MONOSPACE)
        tvApiKey.setTextIsSelectable(true)
        tvApiKey.setPadding(0, dp(3), 0, dp(6))
        card.addView(tvApiKey)
        val row = Ui.row(this)
        btnShowKey = Ui.rowButton(this, "Mostrar", weight = 0.8f)
        btnCopyUrl = Ui.rowButton(this, "Copiar URL", weight = 1f)
        btnCopyKey = Ui.rowButton(this, "Copiar key", weight = 1f)
        btnRegen = Ui.rowButton(this, "Regenerar", weight = 1f)
        row.addView(btnShowKey); row.addView(btnCopyUrl); row.addView(btnCopyKey); row.addView(btnRegen)
        card.addView(row)

        etCustomKey = Ui.edit(this, "Usar mi propia API key (mín. 16 caracteres)", "")
        Ui.fieldRow(this, card, "API KEY PERSONALIZADA", etCustomKey)
        btnSaveKey = Ui.button(this, "Guardar API key personalizada")
        card.addView(btnSaveKey)
        btnSaveKey.setOnClickListener {
            val k = etCustomKey.text.toString()
            if (Engine.setCustomApiKey(k)) {
                etCustomKey.setText("")
                showKey = true
                refreshApiKeyText()
                toast("API key guardada")
            } else toast("Usa al menos 16 caracteres ASCII sin espacios")
        }

        val endpoints = TextView(this)
        endpoints.text = "GET  /api/v1/health · /status · /camera · /cameras · /diagnostics\n" +
            "GET  /api/v1/snapshot.jpg · /stream.mjpg?fps=1..4 · /logs\n" +
            "POST /api/v1/ptz {direction,duration_ms} · /ptz/start · /ptz/stop\n" +
            "POST /api/v1/light {mode} · /led {on} · /rotation {enabled}\n" +
            "POST /api/v1/tracking {enabled} · /resolution {mode}\n" +
            "POST /api/v1/reboot · /reconnect · /scan"
        endpoints.textSize = 10.5f
        endpoints.setTextColor(Palette.MUTED)
        endpoints.setTypeface(Typeface.MONOSPACE)
        endpoints.setLineSpacing(0f, 1.15f)
        endpoints.setPadding(0, dp(10), 0, dp(2))
        card.addView(endpoints)

        btnShowKey.setOnClickListener { showKey = !showKey; btnShowKey.text = if (showKey) "Ocultar" else "Mostrar"; refreshApiKeyText() }
        btnCopyUrl.setOnClickListener { copyToClipboard("URL API", currentApiUrl()); toast("URL copiada") }
        btnCopyKey.setOnClickListener { copyToClipboard("API key", Engine.apiKey); toast("API key copiada") }
        btnRegen.setOnClickListener {
            AlertDialog.Builder(this).setTitle("Regenerar API key")
                .setMessage("La app en la nube tendrá que usar la nueva clave. ¿Continuar?")
                .setPositiveButton("Regenerar") { _, _ -> Engine.regenerateApiKey(); refreshApiKeyText(); toast("Nueva API key generada") }
                .setNegativeButton("Cancelar", null).show()
        }

        val diagCard = Ui.card(this)
        content.addView(diagCard)
        diagCard.addView(Ui.title(this, "Diagnóstico y registro"))
        tvDiag = Ui.value(this, "—", 12f)
        tvDiag.setLineSpacing(0f, 1.2f)
        tvDiag.setTextIsSelectable(true)
        diagCard.addView(tvDiag)
        val diagRow = Ui.row(this)
        btnDiag = Ui.rowButton(this, "Probar diagnóstico de red", weight = 1f)
        diagRow.addView(btnDiag)
        diagCard.addView(diagRow)
        tvSteps = Ui.label(this, "Pasos de la última conexión: —", 11f, Palette.INK)
        tvSteps.setLineSpacing(0f, 1.15f)
        tvSteps.setTypeface(Typeface.MONOSPACE)
        tvSteps.setPadding(0, dp(6), 0, dp(6))
        diagCard.addView(tvSteps)
        btnDiag.setOnClickListener {
            saveFields()
            tvSteps.text = "Ejecutando diagnóstico de red…"
            runAsync {
                Engine.runNetworkDiagnostics()
                runOnUiThread { toast("Diagnóstico terminado (ver registro)") }
            }
        }
        diagCard.addView(Ui.divider(this))
        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.addView(Ui.label(this, "REGISTRO LOCAL", 11f, Palette.MUTED), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val clear = Ui.button(this, "Limpiar", small = true)
        head.addView(clear)
        diagCard.addView(head)
        logsScroll = ScrollView(this)
        val lslp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(170))
        lslp.topMargin = dp(6)
        logsScroll.layoutParams = lslp
        logsScroll.background = Ui.rounded(Color.parseColor("#0B1F2A"), 10, this)
        logsScroll.setPadding(dp(10), dp(8), dp(10), dp(8))
        tvLogs = TextView(this)
        tvLogs.textSize = 10f
        tvLogs.setTextColor(Color.parseColor("#C9F1EA"))
        tvLogs.setTypeface(Typeface.MONOSPACE)
        tvLogs.setLineSpacing(0f, 1.12f)
        tvLogs.setTextIsSelectable(true)
        logsScroll.addView(tvLogs)
        diagCard.addView(logsScroll)
        clear.setOnClickListener { Engine.clearLogs(); lastLogsHash = 0; tvLogs.text = "" }
    }

    // ------------------------------------------------------------------ Fullscreen viewer

    private fun buildFullscreenOverlayIfNeeded() {
        if (::fsOverlay.isInitialized) return
        fsOverlay = FrameLayout(this)
        fsOverlay.setBackgroundColor(Color.BLACK)
        fsOverlay.visibility = View.GONE
        fsOverlay.layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)

        val clip = FrameLayout(this)
        clip.clipChildren = true
        clip.clipToPadding = true
        clip.setBackgroundColor(Color.BLACK)
        fsOverlay.addView(clip, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        fsSurface = SurfaceView(this)
        clip.addView(fsSurface, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        fsSurface.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                fsReady = true
                if (fullscreenOpen) decoder?.setSurface(holder.surface)
            }
            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                if (fullscreenOpen) decoder?.setSurface(holder.surface)
            }
            override fun surfaceDestroyed(holder: SurfaceHolder) {
                fsReady = false
                decoder?.setSurface(null)
            }
        })

        // Top bar
        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        top.setPadding(dp(14), dp(26), dp(14), dp(8))
        val tl = LinearLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        tl.gravity = Gravity.TOP
        fsOverlay.addView(top, tl)
        val titles = LinearLayout(this)
        titles.orientation = LinearLayout.VERTICAL
        tvFsTitle = TextView(this)
        tvFsTitle.text = "CamaraFull"
        tvFsTitle.textSize = 16f
        tvFsTitle.setTextColor(Color.WHITE)
        tvFsTitle.setTypeface(Typeface.DEFAULT_BOLD)
        tvFsTitle.setShadowLayer(4f, 0f, 1f, Color.BLACK)
        titles.addView(tvFsTitle)
        tvFsStats = TextView(this)
        tvFsStats.text = "EN DIRECTO"
        tvFsStats.textSize = 11f
        tvFsStats.setTextColor(Color.parseColor("#C9F1EA"))
        tvFsStats.setShadowLayer(4f, 0f, 1f, Color.BLACK)
        titles.addView(tvFsStats)
        top.addView(titles, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        btnFsClose = Button(this)
        btnFsClose.text = "✕"
        btnFsClose.textSize = 20f
        btnFsClose.setTextColor(Color.WHITE)
        btnFsClose.setTypeface(Typeface.DEFAULT_BOLD)
        btnFsClose.isAllCaps = false
        btnFsClose.minWidth = 0
        btnFsClose.minHeight = 0
        btnFsClose.setPadding(0, 0, 0, 0)
        btnFsClose.background = Ui.rounded(Color.parseColor("#990B1F2A"), 999, this, Color.parseColor("#CCFFFFFF"))
        top.addView(btnFsClose, LinearLayout.LayoutParams(dp(46), dp(46)))
        btnFsClose.setOnClickListener { closeFullscreen() }

        // Left joystick (PTZ)
        joystick = JoystickView(this)
        joystick.onDirection = { dir ->
            if (dir == null) runAsync { Engine.ptzStop() }
            else runAsync { Engine.ptzStart(dir) }
        }
        val jlp = FrameLayout.LayoutParams(dp(150), dp(150))
        jlp.gravity = Gravity.BOTTOM or Gravity.START
        jlp.setMargins(dp(18), 0, 0, dp(26))
        fsOverlay.addView(joystick, jlp)

        // Right zoom joystick
        val rightBox = LinearLayout(this)
        rightBox.orientation = LinearLayout.VERTICAL
        rightBox.gravity = Gravity.CENTER_HORIZONTAL
        tvZoom = TextView(this)
        tvZoom.text = "Zoom 1.0×"
        tvZoom.textSize = 12f
        tvZoom.setTextColor(Color.WHITE)
        tvZoom.setTypeface(Typeface.DEFAULT_BOLD)
        tvZoom.setShadowLayer(4f, 0f, 1f, Color.BLACK)
        rightBox.addView(tvZoom)
        zoomJoystick = ZoomJoystickView(this)
        zoomJoystick.onZoom = { z ->
            fsSurface.scaleX = z
            fsSurface.scaleY = z
            tvZoom.text = String.format(Locale.US, "Zoom %.1f×", z)
        }
        rightBox.addView(zoomJoystick, LinearLayout.LayoutParams(dp(118), dp(118)))
        btnFsPhoto = Button(this)
        btnFsPhoto.text = "◎ Foto"
        btnFsPhoto.textSize = 11f
        btnFsPhoto.setTextColor(Color.WHITE)
        btnFsPhoto.isAllCaps = false
        btnFsPhoto.minWidth = 0
        btnFsPhoto.minHeight = 0
        btnFsPhoto.setPadding(dp(12), dp(6), dp(12), dp(6))
        btnFsPhoto.background = Ui.rounded(Color.parseColor("#990B1F2A"), 999, this, Color.parseColor("#CCFFFFFF"))
        val bplp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(36))
        bplp.topMargin = dp(6)
        rightBox.addView(btnFsPhoto, bplp)
        val rlp = FrameLayout.LayoutParams(dp(150), LinearLayout.LayoutParams.WRAP_CONTENT)
        rlp.gravity = Gravity.BOTTOM or Gravity.END
        rlp.setMargins(0, 0, dp(12), dp(18))
        fsOverlay.addView(rightBox, rlp)
        btnFsPhoto.setOnClickListener { takeSnapshot() }
    }

    private fun openFullscreen() {
        if (!Engine.isConnected()) {
            toast("Conecta primero una cámara")
            return
        }
        buildFullscreenOverlayIfNeeded()
        fullscreenOpen = true
        fsOverlay.visibility = View.VISIBLE
        fsOverlay.bringToFront()
        Engine.acquireVideo("fullscreen")
        applyImmersive(true)
        zoomJoystick.resetZoom()
        tvZoom.text = "Zoom 1.0×"
        if (fsReady) decoder?.setSurface(fsSurface.holder.surface)
        val cam = CameraStore.load(this).firstOrNull { it.id == Engine.activeCameraId }
        tvFsTitle.text = cam?.name ?: "CamaraFull"
    }

    private fun closeFullscreen() {
        if (!fullscreenOpen) return
        runAsync { Engine.ptzStop() }
        joystick.reset()
        zoomJoystick.resetZoom()
        fsSurface.scaleX = 1f
        fsSurface.scaleY = 1f
        fullscreenOpen = false
        Engine.releaseVideo("fullscreen")
        decoder?.setSurface(null)
        fsOverlay.visibility = View.GONE
        applyImmersive(false)
        selectTab(0)
    }

    @Suppress("DEPRECATION")
    private fun applyImmersive(on: Boolean) {
        try {
            if (on) {
                window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
            } else {
                window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
                window.statusBarColor = Color.parseColor("#073B44")
                window.navigationBarColor = Color.WHITE
            }
        } catch (_: Throwable) {
        }
    }

    override fun onBackPressed() {
        if (fullscreenOpen) closeFullscreen() else super.onBackPressed()
    }

    // ------------------------------------------------------------------ Actions

    private fun hasLocationPermission(): Boolean =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun requestLocationPermission(forWifiScan: Boolean, forBleScan: Boolean = false) {
        pendingWifiScan = forWifiScan
        pendingBleScan = forBleScan
        if (!forWifiScan && !forBleScan) pendingConnect = true
        requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), if (forBleScan) 1002 else 1001)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != 1001 && requestCode != 1002) return
        val granted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
        if (!granted) toast("Sin permiso de ubicación Android 7-9 puede ocultar WiFi/BLE; se intentará igualmente.")
        if (pendingWifiScan) { pendingWifiScan = false; startWifiScan() }
        if (pendingBleScan) { pendingBleScan = false; doBleScanFromBridge() }
        if (pendingConnect) { pendingConnect = false; continueConnectAfterPermission() }
    }

    private fun continueConnectAfterPermission() {
        if (Build.VERSION.SDK_INT < 29 && !WifiAssistant.isLocationEnabled(this)) {
            AlertDialog.Builder(this)
                .setTitle("Activar Ubicación")
                .setMessage("Android 7 exige la Ubicación activada para conectar y escanear WiFi. La app no usa tu ubicación ni la envía a ningún sitio.\n\nÁbrela en Ajustes y vuelve a pulsar Conectar, o continúa si ya estás conectado a la WiFi de la cámara.")
                .setPositiveButton("Abrir Ajustes") { _, _ -> try { startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } catch (_: Throwable) {} }
                .setNegativeButton("Continuar") { _, _ -> doConnect() }
                .show()
        } else doConnect()
    }

    private fun doConnect() {
        saveFields()
        val svc = Intent(this, LocalService::class.java)
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(svc) else startService(svc)
        } catch (e: Throwable) {
            Engine.log("No se pudo iniciar el servicio: ${e.message}")
        }
        Engine.startConnect()
        toast("Iniciando conexión automática…")
    }

    private fun saveFields() {
        val port = etPort.text.toString().toIntOrNull() ?: 8080
        val ftpPort = etFtpPort.text.toString().toIntOrNull() ?: 21
        val homeSsidValue = if (::etHomeSsid.isInitialized) etHomeSsid.text.toString() else Engine.homeSsid
        val homePassValue = if (::etHomePass.isInitialized) etHomePass.text.toString() else Engine.homePassword
        val bindKeyValue = if (::etBindKey.isInitialized) etBindKey.text.toString() else Engine.bindKey
        Engine.saveConfig(
            EngineConfig(
                ip = etIp.text.toString(),
                ssid = etSsid.text.toString(),
                apPass = etApPass.text.toString(),
                labelPass = etLabelPass.text.toString(),
                manualKey = etManualKey.text.toString(),
                userKey = etUserKey.text.toString(),
                deviceKey = etKey.text.toString(),
                ftpEnabled = cbFtpEnabled.isChecked,
                ftpHost = etFtpHost.text.toString(),
                ftpPort = ftpPort,
                ftpUser = etFtpUser.text.toString(),
                ftpPass = etFtpPass.text.toString(),
                ftpTryCommon = cbFtpCommon.isChecked,
                ftpExtraPath = etFtpExtraPath.text.toString(),
                homeSsid = homeSsidValue,
                homePass = homePassValue,
                bindKey = bindKeyValue,
                deviceId = Engine.camDeviceId,
                serial = Engine.camSerial,
                mac = Engine.camMac,
                apiPort = port,
                newApiKey = Engine.apiKey,
                reconnect = cbReconnect.isChecked,
                connectAp = cbConnectAp.isChecked,
                resolution = Engine.preferredResolution
            )
        )
    }

    private fun startWifiScan() {
        toast("Escaneando redes WiFi…")
        WifiAssistant.scan(this, 9000) { list ->
            if (list.isEmpty()) {
                toast("No se encontraron redes. Activa Ubicación y WiFi, o escribe el SSID a mano.")
                return@scan
            }
            val labels = list.map { "${it.ssid}   (${it.rssi} dBm${if (it.secured) ", protegida" else ""})" }
            AlertDialog.Builder(this).setTitle("Elegir WiFi")
                .setItems(labels.toTypedArray()) { _, which -> etSsid.setText(list[which].ssid); Engine.log("SSID elegido: ${list[which].ssid}") }
                .setNegativeButton("Cancelar", null).show()
        }
    }

    private fun startBleScanQuick() {
        toast("Escaneando Bluetooth LE…")
        runAsync {
            val list = BleProvisioner.scan(this, 8000) { Engine.log(it) }
            runOnUiThread {
                if (list.isEmpty()) toast("No se encontró el anuncio BLE CAM_. Enciende la cámara y acerca el móvil.")
                else AlertDialog.Builder(this).setTitle("Anuncios BLE YI")
                    .setMessage(list.joinToString("\n") { "${it.name} · ${it.address} · ${it.rssi} dBm" })
                    .setPositiveButton("OK", null).show()
            }
        }
    }

    private fun takeSnapshot() {
        runAsync {
            Engine.acquireVideo("ui-snapshot")
            try {
                val jpeg = Engine.snapshotJpeg()
                if (jpeg == null) {
                    toast("Sin vídeo: espera a que aparezca la imagen o pulsa Conectar.")
                    return@runAsync
                }
                val dir = getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: filesDir
                dir.mkdirs()
                val name = "camarafull_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".jpg"
                val file = File(dir, name)
                FileOutputStream(file).use { it.write(jpeg) }
                Engine.log("Instantánea guardada (${jpeg.size} bytes): ${file.absolutePath}")
                runOnUiThread { toast("Instantánea guardada: ${file.absolutePath}") }
            } finally {
                Engine.releaseVideo("ui-snapshot")
            }
        }
    }

    // ------------------------------------------------------------------ Periodic UI refresh

    private fun refreshUi() {
        val st = Engine.state
        val (pillText, fg, bg) = when (st) {
            ConnState.STREAMING -> Triple("EN DIRECTO", Palette.OK, Palette.OK_BG)
            ConnState.CONNECTED -> Triple("CONECTADA", Palette.OK, Palette.OK_BG)
            ConnState.PREPARING, ConnState.CONNECTING, ConnState.AUTHENTICATING -> Triple("CONECTANDO…", Palette.WARN, Palette.WARN_BG)
            ConnState.ERROR -> Triple("ERROR", Palette.BAD, Palette.BAD_BG)
            ConnState.IDLE -> Triple("DESCONECTADO", Palette.NEUTRAL, Palette.NEUTRAL_BG)
        }
        headerPill.text = pillText
        headerPill.setTextColor(fg)
        headerPill.background = Ui.rounded(bg, 999, this)
        headerState.text = Engine.stateMessage
        headerDevice.text = "ID ${Engine.camDeviceId}"

        val connecting = st == ConnState.PREPARING || st == ConnState.CONNECTING || st == ConnState.AUTHENTICATING
        btnConnect.isEnabled = !connecting
        btnConnect.alpha = if (connecting) 0.55f else 1f
        btnDisconnect.isEnabled = st != ConnState.IDLE
        btnDisconnect.alpha = if (btnDisconnect.isEnabled) 1f else 0.5f

        val connected = Engine.isConnected()
        val activeCam = CameraStore.load(this).firstOrNull { it.id == Engine.activeCameraId }
        tvVisorName.text = if (connected) (activeCam?.name ?: "Cámara conectada") else "Sin cámara conectada"
        tvVisorStatus.text = pillText
        tvVisorStatus.setTextColor(fg)
        tvVisorStatus.background = Ui.rounded(bg, 999, this)
        tvVisorStats.text = if (connected) {
            if (Engine.videoActiveState() && Engine.videoWidth > 0)
                "${Engine.videoWidth}×${Engine.videoHeight} · ${Engine.videoCodec} · ${Engine.fps} fps · ${Engine.kbps} kbps"
            else "Conectada · vídeo en pausa (se activa al abrir el visor)"
        } else "Conecta una cámara en la pestaña Conexiones"

        btnOpenViewer.isEnabled = connected
        btnOpenViewer.alpha = if (connected) 1f else 0.5f
        btnVisorSnapshot.isEnabled = connected
        btnVisorSnapshot.alpha = if (connected) 1f else 0.5f

        // Thumbnail only while the Visor tab is visible, not fullscreen, and connection exists
        val now = System.currentTimeMillis()
        if (currentTab == 0 && !fullscreenOpen && connected && now - lastThumbAt > 2200 && thumbBusy.compareAndSet(false, true)) {
            lastThumbAt = now
            runAsync {
                try {
                    val jpeg = Engine.snapshotJpeg()
                    if (jpeg != null) {
                        thumbnailBytes = jpeg
                        val bmp = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
                        if (bmp != null) runOnUiThread {
                            ivThumb.setImageBitmap(bmp)
                            ivThumb.visibility = View.VISIBLE
                            tvThumbPlaceholder.visibility = View.GONE
                        }
                    }
                } finally {
                    thumbBusy.set(false)
                }
            }
        }
        if (!connected) {
            ivThumb.setImageDrawable(null)
            ivThumb.visibility = View.GONE
            tvThumbPlaceholder.visibility = View.VISIBLE
            tvThumbPlaceholder.text = if (st == ConnState.ERROR) "Sin conexión\n\n${Engine.lastError}" else "Sin vídeo\nConecta una cámara para ver la miniatura"
        } else if (thumbnailBytes == null) {
            tvThumbPlaceholder.visibility = View.VISIBLE
            tvThumbPlaceholder.text = "Conectada\nCargando miniatura…"
        }

        if (fullscreenOpen) {
            tvFsStats.text = if (Engine.state == ConnState.STREAMING && Engine.videoWidth > 0)
                "${Engine.videoWidth}×${Engine.videoHeight} · ${Engine.videoCodec} · ${Engine.fps} fps · ${Engine.kbps} kbps"
            else Engine.stateMessage
        }
        if (pendingOpenViewer && connected) {
            pendingOpenViewer = false
            openFullscreen()
        }

        tvApiUrl.text = currentApiUrl()
        refreshApiKeyText()
        if (now - lastDiagAt > 1000) {
            lastDiagAt = now
            refreshDiagnostics()
            refreshBridgeList(false)
            refreshVisorList(false)
            refreshBleList(false)
        }
        refreshLogs()
    }

    private fun refreshApiKeyText() {
        tvApiKey.text = if (showKey) Engine.apiKey else "•".repeat(32)
    }

    private fun currentApiUrl(): String {
        val port = Engine.apiPortActual
        if (port <= 0) return "API detenida"
        val ip = WifiAssistant.currentWifiIp(this) ?: WifiAssistant.localIpv4Addresses().firstOrNull() ?: "<IP-del-móvil>"
        return "http://$ip:$port"
    }

    private fun refreshDiagnostics() {
        val ci = Engine.cameraInfo
        val sb = StringBuilder()
        sb.append("Android API ").append(Build.VERSION.SDK_INT).append(" · ").append(Build.MODEL).append('\n')
        sb.append("Estado: ").append(Engine.state.name).append(" — ").append(Engine.stateMessage).append('\n')
        sb.append("Vídeo: ").append(if (Engine.videoActiveState()) "activo (bajo demanda)" else "en pausa").append('\n')
        sb.append("Cámara: ").append(Engine.cameraIpFound.ifEmpty { Engine.cameraIp }).append(':').append(Engine.cameraPortFound).append('\n')
        sb.append("ID ").append(Engine.camDeviceId).append(" · SN ").append(Engine.camSerial).append(" · MAC ").append(Engine.camMac).append('\n')
        sb.append("UID PPPP: ").append(Engine.uidText.ifEmpty { "—" }).append('\n')
        sb.append("UID hex: ").append(Engine.uidHex.ifEmpty { "—" }).append('\n')
        sb.append("Firmware: ").append(Engine.firmware.ifEmpty { "—" }).append('\n')
        if (ci != null) {
            sb.append("HW ").append(ci.hardwareVersion).append(" · IF ").append(ci.interfaceVersion)
                .append(" · SD ").append(ci.sdFreeMb).append('/').append(ci.sdTotalMb).append(" MB\n")
            sb.append("Giro 180°: ").append(if (ci.flipped) "Sí" else "No")
                .append(" · Seguimiento: ").append(if (ci.motionTracking) "Sí" else "No").append('\n')
        }
        sb.append("Clave: ").append(if (Engine.deviceKey.isNotBlank()) "${Engine.deviceKey.length} caracteres (guardada)" else "no obtenida")
            .append(" · FTP: ").append(if (Engine.ftpKeyFound) "clave recuperada" else "sin clave")
            .append(" · TNP v").append(Engine.tnpVersionUsed).append('\n')
        if (Engine.recoveryP2pId.isNotBlank()) sb.append("p2pid: ").append(Engine.recoveryP2pId).append('\n')
        if (Engine.previewDid.isNotBlank() || Engine.previewTnpUid.isNotBlank()) {
            sb.append("TCP6000: did=").append(Engine.previewDid.ifEmpty { "—" })
                .append(" · tnp_uid=").append(Engine.previewTnpUid.ifEmpty { "—" }).append('\n')
        }
        sb.append("WiFi teléfono: ").append(WifiAssistant.currentSsid(this) ?: "—")
            .append(" · IP ").append(WifiAssistant.currentWifiIp(this) ?: "—")
            .append(" · ").append(WifiAssistant.currentWifiFrequency(this)).append(" MHz\n")
        sb.append("VPN: ").append(if (Engine.vpnDetected) "sí (socket enlazado a WiFi)" else "no")
            .append(" · AP automático: ").append(if (Engine.autoConnectAp) "sí" else "no").append('\n')
        sb.append("API: ").append(if (Engine.apiPortActual > 0) "0.0.0.0:${Engine.apiPortActual}" else "detenida")
            .append(" · resolución: ").append(Engine.preferredResolution)
        tvDiag.text = sb.toString()

        val stepText = StringBuilder()
        val steps = Engine.diagSteps()
        if (steps.isEmpty()) stepText.append("Pasos de la última conexión: —")
        else {
            for (s in steps) stepText.append('[').append(s.status.name).append("] ").append(s.label).append(": ").append(s.detail).append('\n')
            val cands = Engine.candidateLines()
            if (cands.isNotEmpty()) stepText.append("Claves: ").append(cands.joinToString(" ; "))
        }
        tvSteps.text = stepText.toString()
    }

    private fun refreshLogs() {
        val lines = Engine.logSnapshot(45)
        val text = lines.joinToString("\n")
        val hash = text.hashCode()
        if (hash != lastLogsHash) {
            lastLogsHash = hash
            tvLogs.text = text
            logsScroll.post { logsScroll.fullScroll(View.FOCUS_DOWN) }
        }
    }

    // ------------------------------------------------------------------ Helpers / lifecycle

    private fun runAsync(block: () -> Unit) {
        Thread({ try { block() } catch (e: Throwable) { Engine.log("UI acción: ${e.message}") } }, "MyMUiAction").apply { isDaemon = true; start() }
    }

    private fun toast(message: String) {
        runOnUiThread { Toast.makeText(this, message, Toast.LENGTH_SHORT).show() }
    }

    private fun copyToClipboard(label: String, text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    private fun hideKeyboard(view: View) {
        try {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(view.windowToken, 0)
            view.clearFocus()
        } catch (_: Throwable) {
        }
    }

    override fun onStart() {
        super.onStart()
        if (!mainBuilt) return
        if (fullscreenOpen) {
            Engine.acquireVideo("fullscreen")
            if (fsReady) decoder?.setSurface(fsSurface.holder.surface)
        } else if (currentTab == 0) {
            Engine.acquireVideo("visor")
        }
    }

    override fun onStop() {
        super.onStop()
        if (!mainBuilt) return
        // Mobile data saving: no video when the app is in background.
        Engine.releaseVideo("visor")
        Engine.releaseVideo("fullscreen")
        Engine.releaseVideo("ui-snapshot")
        try { decoder?.setSurface(null) } catch (_: Throwable) {}
    }

    override fun onDestroy() {
        handler.removeCallbacks(pollRunnable)
        try { Engine.releaseVideo("visor"); Engine.releaseVideo("fullscreen"); Engine.releaseVideo("ui-snapshot") } catch (_: Throwable) {}
        try { decoder?.stop() } catch (_: Throwable) {}
        Engine.attachDecoder(null)
        super.onDestroy()
    }
}
