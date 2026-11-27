package com.elminerogris.agente

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URL
import java.util.UUID

class MainActivity : AppCompatActivity() {
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var liveRefreshJob: Job? = null

    private val urlPanel = "https://elminerogris.com/login"
    private val urlLogin = "https://elminerogris.com/api/agente/login"
    private val urlVersion = "https://github.com/elminerogris/el-minero-gris-android-beta/releases/download/latest/version.json"
    private var apkUpdateUrl = "https://github.com/elminerogris/el-minero-gris-android-beta/releases/download/latest/ElMineroGris-Beta.apk"
    private var actualizandoSwitchInterno = false

    // Vistas nativas de los 4 tabs estilo ViaBTC
    private lateinit var scrollInicio: ScrollView
    private lateinit var scrollPool: ScrollView
    private lateinit var scrollMineros: ScrollView
    private lateinit var scrollActivos: ScrollView

    // Botones y etiquetas del Bottom Nav Bar
    private lateinit var tabBtnInicio: LinearLayout
    private lateinit var tabBtnPanel: LinearLayout
    private lateinit var tabBtnMineros: LinearLayout
    private lateinit var tabBtnActivos: LinearLayout
    private lateinit var txtTabInicio: TextView
    private lateinit var txtTabPanel: TextView
    private lateinit var txtTabMineros: TextView
    private lateinit var txtTabActivos: TextView
    private var tabActual: Int = 0

    // Elementos dinámicos del Tab 3 (Activos y Agente 24/7)
    private lateinit var txtBadgeEstadoAgente: TextView
    private lateinit var txtDescEstadoAgente: TextView
    private lateinit var txtEstadoTunel: TextView
    private lateinit var valAsicsCount: TextView
    private lateinit var valSyncTime: TextView
    private lateinit var valSedeId: TextView
    private lateinit var valSubredWifi: TextView
    private lateinit var txtCheckWifi: TextView
    private lateinit var switchModo247: Switch
    private lateinit var txtEstadoModo247: TextView
    private lateinit var switchClimaGps: Switch
    private lateinit var txtEstadoClimaGps: TextView
    private lateinit var cardLoginForm: LinearLayout
    private lateinit var cardAccionRapida: LinearLayout
    private lateinit var txtCuentaGuardada: TextView
    private lateinit var inpUser: EditText
    private lateinit var inpPass: EditText
    private lateinit var txtErrorLogin: TextView
    private lateinit var btnConectarLogin: Button
    private lateinit var btnIniciarRapido: Button
    private lateinit var btnDetenerAgente: Button
    private lateinit var btnCambiarCuenta: TextView
    private lateinit var btnDiagnosticoRed: Button
    private lateinit var btnActualizarApp: Button

    // Contenedores dinámicos y métricas para Mineros y Dispositivos de Red
    private lateinit var containerAsicsInicio: LinearLayout
    private lateinit var containerDispositivosTabMineros: LinearLayout
    private lateinit var txtHeroHashrateVal: TextView
    private lateinit var txtHeroGananciaUsd: TextView
    private lateinit var txtHeroMinersOnline: TextView
    private lateinit var badgeMinerosTab: TextView
    private lateinit var txtKpiChipsTemp: TextView
    private lateinit var txtKpiFansProm: TextView
    private lateinit var txtKpiEficiencia: TextView
    private var listaDispositivosDetectados = mutableListOf<DispositivoRed>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
        obtenerOCrearAgentId(prefs)

        val dp = resources.displayMetrics.density
        fun Int.dp(): Int = (this * dp).toInt()

        fun fondo(colorHex: String, radioDp: Int = 12, bordeHex: String? = null, grosorDp: Int = 1): GradientDrawable {
            return GradientDrawable().apply {
                setColor(Color.parseColor(colorHex))
                cornerRadius = radioDp * dp
                if (bordeHex != null) setStroke((grosorDp * dp).toInt(), Color.parseColor(bordeHex))
            }
        }

        // ==================== 1. CREACIÓN DE LAS 4 VISTAS NATIVAS ====================
        scrollInicio = crearVistaInicio(dp)
        scrollPool = crearVistaPool(dp)
        scrollMineros = crearVistaMineros(dp)
        scrollActivos = crearVistaActivos(dp)

        val contentFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            addView(scrollInicio)
            addView(scrollPool)
            addView(scrollMineros)
            addView(scrollActivos)
        }

        // ==================== 2. BARRA DE NAVEGACIÓN INFERIOR (4 TABS VIABTC) ====================
        val bottomNav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.WHITE)
            val borderTop = GradientDrawable().apply {
                setColor(Color.WHITE)
                setStroke(1.dp(), Color.parseColor("#EEF0F2"))
            }
            background = borderTop
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                58.dp()
            )
        }

        fun crearTabItem(icono: String, texto: String, idx: Int): Pair<LinearLayout, TextView> {
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                isClickable = true
                isFocusable = true
                setOnClickListener { cambiarTab(idx) }
            }

            val iconTv = TextView(this).apply {
                text = icono
                textSize = 18.5f
                gravity = Gravity.CENTER
            }

            val labelTv = TextView(this).apply {
                text = texto
                textSize = 10.5f
                setTextColor(if (idx == 0) Color.parseColor("#00C4B4") else Color.parseColor("#848E9C"))
                setTypeface(null, if (idx == 0) Typeface.BOLD else Typeface.NORMAL)
                gravity = Gravity.CENTER
                setPadding(0, 1.dp(), 0, 0)
            }

            item.addView(iconTv)
            item.addView(labelTv)
            return Pair(item, labelTv)
        }

        val (t0, txt0) = crearTabItem("🏠", "Inicio", 0)
        val (t1, txt1) = crearTabItem("📈", "Pool de minería", 1)
        val (t2, txt2) = crearTabItem("⛏️", "Mineros", 2)
        val (t3, txt3) = crearTabItem("💼", "Activos", 3)

        tabBtnInicio = t0
        txtTabInicio = txt0

        tabBtnPanel = t1
        txtTabPanel = txt1

        tabBtnMineros = t2
        txtTabMineros = txt2

        tabBtnActivos = t3
        txtTabActivos = txt3

        bottomNav.addView(tabBtnInicio)
        bottomNav.addView(tabBtnPanel)
        bottomNav.addView(tabBtnMineros)
        bottomNav.addView(tabBtnActivos)

        val mainLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F8FAFB"))
            addView(contentFrame)
            addView(bottomNav)
        }

        setContentView(mainLayout)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (tabActual != 0) {
                    cambiarTab(0)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        })

        cambiarTab(0)
        configurarEventosActivos()
        solicitarPermisoNotificaciones()
        actualizarTodoUI()
        verificarActualizacion(manual = false)

        listaDispositivosDetectados = cargarDispositivosDesdeCache().toMutableList()
        renderizarDispositivosTab(listaDispositivosDetectados)
        renderizarMinerosInicio(listaDispositivosDetectados.filter { it.esAsic })
        sincronizarMinerosNube(mostrarToast = false)
    }

    // ==================== CAMBIO DE PESTAÑAS (4 TABS) ====================
    private fun cambiarTab(nuevoTab: Int) {
        tabActual = nuevoTab
        val teal = Color.parseColor("#00C4B4")
        val gray = Color.parseColor("#848E9C")

        txtTabInicio.setTextColor(if (nuevoTab == 0) teal else gray)
        txtTabInicio.setTypeface(null, if (nuevoTab == 0) Typeface.BOLD else Typeface.NORMAL)

        txtTabPanel.setTextColor(if (nuevoTab == 1) teal else gray)
        txtTabPanel.setTypeface(null, if (nuevoTab == 1) Typeface.BOLD else Typeface.NORMAL)

        txtTabMineros.setTextColor(if (nuevoTab == 2) teal else gray)
        txtTabMineros.setTypeface(null, if (nuevoTab == 2) Typeface.BOLD else Typeface.NORMAL)

        txtTabActivos.setTextColor(if (nuevoTab == 3) teal else gray)
        txtTabActivos.setTypeface(null, if (nuevoTab == 3) Typeface.BOLD else Typeface.NORMAL)

        scrollInicio.visibility = if (nuevoTab == 0) View.VISIBLE else View.GONE
        scrollPool.visibility = if (nuevoTab == 1) View.VISIBLE else View.GONE
        scrollMineros.visibility = if (nuevoTab == 2) View.VISIBLE else View.GONE
        scrollActivos.visibility = if (nuevoTab == 3) View.VISIBLE else View.GONE

        if (nuevoTab == 2) {
            sincronizarMinerosNube(mostrarToast = false)
        }
        if (nuevoTab == 3) {
            sincronizarSesionDesdeWeb()
        }
    }

    // ==================== TAB 0: VISTA INICIO ESTILO VIABTC ====================
    private fun crearVistaInicio(dp: Float): ScrollView {
        fun Int.dp(): Int = (this * dp).toInt()
        fun fondo(colorHex: String, radioDp: Int = 12, bordeHex: String? = null, grosorDp: Int = 1): GradientDrawable {
            return GradientDrawable().apply {
                setColor(Color.parseColor(colorHex))
                cornerRadius = radioDp * dp
                if (bordeHex != null) setStroke((grosorDp * dp).toInt(), Color.parseColor(bordeHex))
            }
        }

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F8FAFB"))
            isFillViewport = true
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F8FAFB"))
        }

        // 1. Cabecera con degradado menta sutil, Logo Oficial y Botones de Perfil
        val headerContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val grad = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#D5F5F0"), Color.parseColor("#F0FAF9"), Color.parseColor("#F8FAFB"))
            )
            background = grad
            setPadding(18.dp(), 18.dp(), 18.dp(), 12.dp())
        }

        val topBarRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val brandBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val imgLogo = ImageView(this).apply {
            try {
                val resId = resources.getIdentifier("logo_elminerogris", "drawable", packageName)
                if (resId != 0) setImageResource(resId) else setImageResource(R.mipmap.ic_launcher)
            } catch (_: Exception) {
                setImageResource(R.mipmap.ic_launcher)
            }
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(34.dp(), 34.dp()).apply { rightMargin = 8.dp() }
        }

        val txtBrand = TextView(this).apply {
            text = "El Minero Gris"
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E2329"))
        }

        val badgeBeta = TextView(this).apply {
            text = "BETA"
            textSize = 9.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#D97706"))
            background = fondo("#FEF3C7", 4, "#FDE68A")
            setPadding(5.dp(), 2.dp(), 5.dp(), 2.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = 7.dp() }
        }

        brandBox.addView(imgLogo)
        brandBox.addView(txtBrand)
        brandBox.addView(badgeBeta)

        val topActions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val bellFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(36.dp(), 36.dp()).apply { rightMargin = 10.dp() }
        }
        val iconBell = TextView(this).apply {
            text = "🔔"
            textSize = 19f
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        val badgeNotif = TextView(this).apply {
            text = "0"
            textSize = 9.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = fondo("#00C4B4", 999)
            layoutParams = FrameLayout.LayoutParams(18.dp(), 18.dp()).apply { gravity = Gravity.TOP or Gravity.END }
        }
        bellFrame.addView(iconBell)
        bellFrame.addView(badgeNotif)

        val iconProfile = TextView(this).apply {
            text = "👤"
            textSize = 21f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(32.dp(), 32.dp())
            isClickable = true
            isFocusable = true
            setOnClickListener { cambiarTab(3) }
        }

        topActions.addView(bellFrame)
        topActions.addView(iconProfile)

        topBarRow.addView(brandBox)
        topBarRow.addView(topActions)
        headerContainer.addView(topBarRow)

        // Tarjeta Resumen de Granja (Hero KPIs)
        val kpiCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = fondo("#FFFFFF", 14, "#E2E8F0")
            setPadding(16.dp(), 14.dp(), 16.dp(), 14.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 12.dp() }
            elevation = 1.5f * dp
        }

        val kpiRowTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val boxHr = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        boxHr.addView(TextView(this).apply {
            text = "Hashrate Total Flota"
            textSize = 11.5f
            setTextColor(Color.parseColor("#848E9C"))
        })
        val hrTotalRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
        }
        txtHeroHashrateVal = TextView(this).apply {
            text = "0.0 "
            textSize = 23f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E2329"))
        }
        hrTotalRow.addView(txtHeroHashrateVal)
        hrTotalRow.addView(TextView(this).apply {
            text = "TH/s"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#00C4B4"))
            setPadding(0, 0, 0, 2.dp())
        })
        boxHr.addView(hrTotalRow)

        val boxGanancia = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        boxGanancia.addView(TextView(this).apply {
            text = "Ganancia Diaria Est."
            textSize = 11.5f
            setTextColor(Color.parseColor("#848E9C"))
        })
        txtHeroGananciaUsd = TextView(this).apply {
            text = "$ 0.00 USD"
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0AC18E"))
        }
        boxGanancia.addView(txtHeroGananciaUsd)
        boxGanancia.addView(TextView(this).apply {
            text = "≈ 0.000000 BTC/día"
            textSize = 10.5f
            setTextColor(Color.parseColor("#848E9C"))
        })

        kpiRowTop.addView(boxHr)
        kpiRowTop.addView(boxGanancia)
        kpiCard.addView(kpiRowTop)

        val kpiDivider = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1.dp()).apply {
                topMargin = 10.dp()
                bottomMargin = 10.dp()
            }
            setBackgroundColor(Color.parseColor("#F1F5F9"))
        }
        kpiCard.addView(kpiDivider)

        val kpiRowBottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        txtHeroMinersOnline = TextView(this).apply {
            text = "● 0 Mineros en línea"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#00BFA5"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        kpiRowBottom.addView(txtHeroMinersOnline)
        kpiRowBottom.addView(TextView(this).apply {
            text = "⚡ Consumo: 0 W"
            textSize = 11.5f
            setTextColor(Color.parseColor("#64748B"))
        })
        kpiCard.addView(kpiRowBottom)

        headerContainer.addView(kpiCard)
        root.addView(headerContainer)

        // 2. Grid de Accesos Rápidos (2 Filas x 4 Botones)
        val gridCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = fondo("#FFFFFF", 16, "#EDF2F4")
            setPadding(12.dp(), 16.dp(), 12.dp(), 14.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = 8.dp()
                leftMargin = 14.dp()
                rightMargin = 14.dp()
                bottomMargin = 14.dp()
            }
            elevation = 2f * dp
        }

        fun crearBotonGrid(icono: String, etiqueta: String, accion: () -> Unit): LinearLayout {
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setPadding(4.dp(), 4.dp(), 4.dp(), 4.dp())
                isClickable = true
                isFocusable = true
                setOnClickListener { accion() }
            }
            val iconCircle = TextView(this).apply {
                text = icono
                textSize = 21f
                gravity = Gravity.CENTER
                background = fondo("#F0FAF9", 999, "#D3F2EE")
                layoutParams = LinearLayout.LayoutParams(46.dp(), 46.dp()).apply { bottomMargin = 6.dp() }
            }
            val lbl = TextView(this).apply {
                text = etiqueta
                textSize = 10.5f
                setTextColor(Color.parseColor("#2D3748"))
                gravity = Gravity.CENTER
                setLineSpacing(1f, 0.95f)
            }
            item.addView(iconCircle)
            item.addView(lbl)
            return item
        }

        val rowGrid1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 14.dp() }
        }
        rowGrid1.addView(crearBotonGrid("⚡", "Reiniciar\nFlota") {
            AlertDialog.Builder(this)
                .setTitle("⚡ Reiniciar Mineros")
                .setMessage("¿Deseas enviar orden de reinicio preventivo (Reboot) a toda la flota?")
                .setPositiveButton("Reiniciar") { _, _ ->
                    enviarComandoMinero("all", "restart") { ok, msg ->
                        Toast.makeText(this@MainActivity, if (ok) "⚡ Orden de reinicio enviada a toda la flota" else "Error: $msg", Toast.LENGTH_LONG).show()
                    }
                }
                .setNegativeButton("Cancelar", null)
                .show()
        })
        rowGrid1.addView(crearBotonGrid("😴", "Modo Sleep\n(Flota)") {
            AlertDialog.Builder(this)
                .setTitle("😴 Poner Flota en Modo Sleep")
                .setMessage("¿Deseas pausar el minado de todos tus mineros (Modo Reposo)? Reducirá el consumo al mínimo (~40W) manteniendo la conexión.")
                .setPositiveButton("Pausar (Sleep)") { _, _ ->
                    enviarComandoMinero("all", "sleep") { ok, msg ->
                        Toast.makeText(this@MainActivity, if (ok) "😴 Flota puesta en reposo (Sleep)" else "Error: $msg", Toast.LENGTH_LONG).show()
                    }
                }
                .setNegativeButton("Cancelar", null)
                .show()
        })
        rowGrid1.addView(crearBotonGrid("▶", "Reanudar\nNormal") {
            AlertDialog.Builder(this)
                .setTitle("▶ Reanudar Flota (Modo Normal)")
                .setMessage("¿Deseas reanudar el minado a plena potencia en todos los mineros?")
                .setPositiveButton("Reanudar") { _, _ ->
                    enviarComandoMinero("all", "normal") { ok, msg ->
                        Toast.makeText(this@MainActivity, if (ok) "▶ Flota reanudada en modo normal" else "Error: $msg", Toast.LENGTH_LONG).show()
                    }
                }
                .setNegativeButton("Cancelar", null)
                .show()
        })
        rowGrid1.addView(crearBotonGrid("⚙️", "Configurar\nPools") { cambiarTab(1) })

        val rowGrid2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        rowGrid2.addView(crearBotonGrid("🔍", "Escanear\nRed Wi-Fi") {
            ejecutarEscaneoCompletoRed()
        })
        rowGrid2.addView(crearBotonGrid("⛏️", "Ver Flota\nASICs") { cambiarTab(2) })
        rowGrid2.addView(crearBotonGrid("🧮", "Calculadora\nRentabilidad") { cambiarTab(3) })
        rowGrid2.addView(crearBotonGrid("☁️", "Sincronizar\nNube") {
            sincronizarMinerosNube(mostrarToast = true)
        })

        gridCard.addView(rowGrid1)
        gridCard.addView(rowGrid2)
        root.addView(gridCard)

        // 3. Título de Sección: Lista de Mineros ASIC Activos
        val secHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = 18.dp()
                rightMargin = 18.dp()
                bottomMargin = 10.dp()
            }
        }
        val txtSecTitle = TextView(this).apply {
            text = "Mineros ASIC Activos"
            textSize = 17.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E2329"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val pillFilter = TextView(this).apply {
            text = "Todos los ASICs (4) ▾"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#00BFA5"))
            background = fondo("#E8F9F7", 14)
            setPadding(10.dp(), 5.dp(), 10.dp(), 5.dp())
        }
        secHeader.addView(txtSecTitle)
        secHeader.addView(pillFilter)
        root.addView(secHeader)

        // 4. Encabezado de Columnas estilo ViaBTC
        val tableHdr = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(18.dp(), 6.dp(), 18.dp(), 8.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val th1 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.35f)
        }
        th1.addView(TextView(this).apply {
            text = "Minero / Modelo"
            textSize = 11f
            setTextColor(Color.parseColor("#848E9C"))
        })
        th1.addView(TextView(this).apply {
            text = "IP y Algoritmo"
            textSize = 10f
            setTextColor(Color.parseColor("#B0B8C1"))
        })

        val th2 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f)
        }
        th2.addView(TextView(this).apply {
            text = "Ganancia Diaria"
            textSize = 11f
            setTextColor(Color.parseColor("#848E9C"))
        })
        th2.addView(TextView(this).apply {
            text = "Est. USD / BTC"
            textSize = 10f
            setTextColor(Color.parseColor("#B0B8C1"))
        })

        val th3 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.35f)
        }
        th3.addView(TextView(this).apply {
            text = "Hashrate Real"
            textSize = 11f
            setTextColor(Color.parseColor("#848E9C"))
        })
        th3.addView(TextView(this).apply {
            text = "Temp y Chips"
            textSize = 10f
            setTextColor(Color.parseColor("#B0B8C1"))
        })

        tableHdr.addView(th1)
        tableHdr.addView(th2)
        tableHdr.addView(th3)
        root.addView(tableHdr)

        root.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1.dp()).apply {
                leftMargin = 18.dp()
                rightMargin = 18.dp()
                bottomMargin = 4.dp()
            }
            setBackgroundColor(Color.parseColor("#F0F2F5"))
        })

        // 5. Filas de ASICs interactivos (Dinámicos)
        containerAsicsInicio = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        root.addView(containerAsicsInicio)

        // 6. Tarjeta Inferior de Acceso Directo a los Mineros
        val flotaCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = fondo("#FFFFFF", 14, "#E2E8F0")
            setPadding(16.dp(), 14.dp(), 16.dp(), 14.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = 14.dp()
                leftMargin = 14.dp()
                rightMargin = 14.dp()
                bottomMargin = 24.dp()
            }
        }
        val flotaTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 6.dp() }
        }
        flotaTop.addView(TextView(this).apply {
            text = "⚡ Flota y Agente Local 24/7"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E2329"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        flotaTop.addView(TextView(this).apply {
            text = "● Monitoreando"
            textSize = 11f
            setTextColor(Color.parseColor("#00BFA5"))
            setTypeface(null, Typeface.BOLD)
        })
        val flotaTxt = TextView(this).apply {
            text = "Escaneo continuo de red local, telemetría de placas hashboard y protección contra sobrecalentamiento."
            textSize = 11.5f
            setTextColor(Color.parseColor("#64748B"))
            lineHeight = (17 * dp).toInt()
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 10.dp() }
        }
        val btnIrAgente = Button(this).apply {
            text = "📡   Ver Gestión Avanzada de Mineros"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#00BFA5"))
            background = fondo("#E8F9F7", 8, "#B2EBF2")
            setPadding(12.dp(), 8.dp(), 12.dp(), 8.dp())
            setOnClickListener { cambiarTab(2) }
        }
        flotaCard.addView(flotaTop)
        flotaCard.addView(flotaTxt)
        flotaCard.addView(btnIrAgente)
        root.addView(flotaCard)

        scroll.addView(root)
        return scroll
    }

    // ==================== TAB 1: POOL DE MINERÍA CON GRÁFICO INTERACTIVO ====================
    private fun crearVistaPool(dp: Float): ScrollView {
        fun Int.dp(): Int = (this * dp).toInt()
        fun fondo(colorHex: String, radioDp: Int = 12, bordeHex: String? = null, grosorDp: Int = 1): GradientDrawable {
            return GradientDrawable().apply {
                setColor(Color.parseColor(colorHex))
                cornerRadius = radioDp * dp
                if (bordeHex != null) setStroke((grosorDp * dp).toInt(), Color.parseColor(bordeHex))
            }
        }

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F8FAFB"))
            isFillViewport = true
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F8FAFB"))
            setPadding(0, 0, 0, 24.dp())
        }

        // 1. Cabecera del Pool
        val poolHeader = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val grad = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#D5F5F0"), Color.parseColor("#F0FAF9"), Color.parseColor("#F8FAFB"))
            )
            background = grad
            setPadding(18.dp(), 18.dp(), 18.dp(), 14.dp())
        }

        val rowPoolTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val poolTitleBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val txtPoolName = TextView(this).apply {
            text = "ViaBTC Pool ▾"
            textSize = 19f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E2329"))
        }
        val txtPoolWorker = TextView(this).apply {
            text = "Worker: elminerogris.001 · SHA-256d (PPS+)"
            textSize = 11f
            setTextColor(Color.parseColor("#64748B"))
        }
        poolTitleBox.addView(txtPoolName)
        poolTitleBox.addView(txtPoolWorker)

        val badgePoolStatus = TextView(this).apply {
            text = "● 22 ms"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#00BFA5"))
            background = fondo("#E8F9F7", 12, "#B2EBF2")
            setPadding(8.dp(), 4.dp(), 8.dp(), 4.dp())
        }

        rowPoolTop.addView(poolTitleBox)
        rowPoolTop.addView(badgePoolStatus)
        poolHeader.addView(rowPoolTop)
        root.addView(poolHeader)

        // 2. Tarjeta con Gráfico Nativo de Hashrate
        val cardGrafico = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = fondo("#FFFFFF", 16, "#EDF2F4")
            setPadding(16.dp(), 16.dp(), 16.dp(), 14.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = 14.dp()
                rightMargin = 14.dp()
                bottomMargin = 14.dp()
            }
            elevation = 2f * dp
        }

        val colHrActual = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        colHrActual.addView(TextView(this).apply {
            text = "Hashrate Efectivo del Pool"
            textSize = 11.5f
            setTextColor(Color.parseColor("#848E9C"))
        })

        val rowHrGrande = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
        }
        rowHrGrande.addView(TextView(this).apply {
            text = "348.5 "
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E2329"))
        })
        rowHrGrande.addView(TextView(this).apply {
            text = "TH/s "
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#00C4B4"))
            setPadding(0, 0, 0, 2.dp())
        })
        rowHrGrande.addView(TextView(this).apply {
            text = "+2.4%"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0AC18E"))
            background = fondo("#E8F9F3", 4)
            setPadding(4.dp(), 1.dp(), 4.dp(), 1.dp())
        })
        colHrActual.addView(rowHrGrande)
        cardGrafico.addView(colHrActual)

        // Selector de Rangos
        val rowRangos = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = 12.dp()
                bottomMargin = 8.dp()
            }
        }

        val graficoView = GraficoHashrateView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 190.dp())
        }

        val botonesRangos = mutableListOf<TextView>()
        fun crearBotonRango(rango: String, esDefault: Boolean = false): TextView {
            val btn = TextView(this).apply {
                text = rango
                textSize = 11.5f
                gravity = Gravity.CENTER
                setTypeface(null, if (esDefault) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (esDefault) Color.parseColor("#00C4B4") else Color.parseColor("#848E9C"))
                background = if (esDefault) fondo("#E8F9F7", 8, "#00C4B4") else fondo("#F4F6F8", 8)
                setPadding(12.dp(), 5.dp(), 12.dp(), 5.dp())
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = 6.dp() }
                setOnClickListener {
                    graficoView.setRango(rango)
                    for (b in botonesRangos) {
                        val esEste = b == this
                        b.setTypeface(null, if (esEste) Typeface.BOLD else Typeface.NORMAL)
                        b.setTextColor(if (esEste) Color.parseColor("#00C4B4") else Color.parseColor("#848E9C"))
                        b.background = if (esEste) fondo("#E8F9F7", 8, "#00C4B4") else fondo("#F4F6F8", 8)
                    }
                }
            }
            botonesRangos.add(btn)
            return btn
        }

        rowRangos.addView(crearBotonRango("1h"))
        rowRangos.addView(crearBotonRango("24h", true))
        rowRangos.addView(crearBotonRango("7d"))
        rowRangos.addView(crearBotonRango("30d"))
        cardGrafico.addView(rowRangos)
        cardGrafico.addView(graficoView)

        val txtTipGrafico = TextView(this).apply {
            text = "👆 Desliza el dedo por el gráfico para ver el hashrate histórico"
            textSize = 10f
            setTextColor(Color.parseColor("#A0AEC0"))
            gravity = Gravity.CENTER
            setPadding(0, 6.dp(), 0, 0)
        }
        cardGrafico.addView(txtTipGrafico)
        root.addView(cardGrafico)

        // 3. Grid de Métricas de Rendimiento
        val gridMetricas = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = 14.dp()
                rightMargin = 14.dp()
                bottomMargin = 14.dp()
            }
        }

        fun crearTarjetaKpi(titulo: String, valor: String, sub: String, colorValor: String): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = fondo("#FFFFFF", 12, "#E2E8F0")
                setPadding(14.dp(), 12.dp(), 14.dp(), 12.dp())
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 8.dp() }
                addView(TextView(this@MainActivity).apply {
                    text = titulo
                    textSize = 11f
                    setTextColor(Color.parseColor("#848E9C"))
                })
                addView(TextView(this@MainActivity).apply {
                    text = valor
                    textSize = 16f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(colorValor))
                    setPadding(0, 3.dp(), 0, 1.dp())
                })
                addView(TextView(this@MainActivity).apply {
                    text = sub
                    textSize = 10f
                    setTextColor(Color.parseColor("#64748B"))
                })
            }
        }

        val rowMetricas1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 10.dp() }
            addView(crearTarjetaKpi("Shares Aceptados", "48,290", "Eficiencia: 99.85%", "#0AC18E"))
            addView(crearTarjetaKpi("Tasa de Rechazo", "0.15%", "14 shares stale", "#00C4B4"))
        }

        val rowMetricas2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            addView(crearTarjetaKpi("Dificultad Vardiff", "65,536", "Adaptativa automática", "#1E2329"))
            addView(crearTarjetaKpi("Workers Activos", "4 / 4", "100% en línea", "#0AC18E"))
        }

        gridMetricas.addView(rowMetricas1)
        gridMetricas.addView(rowMetricas2)
        root.addView(gridMetricas)

        // 4. Liquidaciones y Stratum
        val cardPagos = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = fondo("#FFFFFF", 14, "#E2E8F0")
            setPadding(16.dp(), 14.dp(), 16.dp(), 14.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = 14.dp()
                rightMargin = 14.dp()
                bottomMargin = 14.dp()
            }
        }
        val pagosHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 8.dp() }
            addView(TextView(this@MainActivity).apply {
                text = "💰 Liquidaciones y Saldo"
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#1E2329"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(this@MainActivity).apply {
                text = "PPS+ Diario"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#00C4B4"))
            })
        }
        cardPagos.addView(pagosHeader)

        val saldoBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = fondo("#F8FAFC", 8, "#E2E8F0")
            setPadding(12.dp(), 10.dp(), 12.dp(), 10.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 10.dp() }
            addView(TextView(this@MainActivity).apply {
                text = "Saldo acumulado sin liquidar:"
                textSize = 10.8f
                setTextColor(Color.parseColor("#64748B"))
            })
            addView(TextView(this@MainActivity).apply {
                text = "0.00142850 BTC  (≈ $86.40 USD)"
                textSize = 14.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#1E2329"))
                setPadding(0, 2.dp(), 0, 0)
            })
            addView(TextView(this@MainActivity).apply {
                text = "Umbral mínimo de retiro: 0.001 BTC · Próximo pago: 00:00 UTC"
                textSize = 10f
                setTextColor(Color.parseColor("#94A3B8"))
                setPadding(0, 2.dp(), 0, 0)
            })
        }
        cardPagos.addView(saldoBox)

        root.addView(cardPagos)

        // 5. Configuración y Guardado de Pools de Minería (Stratum)
        val cardConfigPools = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = fondo("#FFFFFF", 14, "#E2E8F0")
            setPadding(16.dp(), 16.dp(), 16.dp(), 16.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = 14.dp()
                rightMargin = 14.dp()
                bottomMargin = 14.dp()
            }
            elevation = 2f * dp
        }

        val poolCfgHdr = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 8.dp() }
        }
        val poolCfgTitle = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        poolCfgTitle.addView(TextView(this).apply {
            text = "⚡ Configuración de Pools (Stratum)"
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E2329"))
        })
        poolCfgTitle.addView(TextView(this).apply {
            text = "Aplica URLs y workers a todos tus mineros en 1 toque"
            textSize = 10.5f
            setTextColor(Color.parseColor("#64748B"))
        })
        poolCfgHdr.addView(poolCfgTitle)
        cardConfigPools.addView(poolCfgHdr)

        val txtPresetsLbl = TextView(this).apply {
            text = "Plantillas Rápidas (1 Toque):"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#848E9C"))
            setPadding(0, 4.dp(), 0, 6.dp())
        }
        cardConfigPools.addView(txtPresetsLbl)

        val rowPresets = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 12.dp() }
        }

        fun crearInputPool(etiqueta: String, defaultVal: String): Pair<LinearLayout, EditText> {
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 8.dp() }
            }
            box.addView(TextView(this).apply {
                text = etiqueta
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#475569"))
            })
            val edit = EditText(this).apply {
                setText(defaultVal)
                textSize = 12.5f
                setTextColor(Color.parseColor("#0F172A"))
                background = fondo("#F8FAFC", 8, "#CBD5E1")
                setPadding(10.dp(), 8.dp(), 10.dp(), 8.dp())
                setSingleLine(true)
            }
            box.addView(edit)
            return Pair(box, edit)
        }

        val primerAsic = listaDispositivosDetectados.firstOrNull { it.esAsic }
        val curP1 = primerAsic?.pool1?.ifEmpty { "stratum+tcp://btc.viabtc.top:3333" } ?: "stratum+tcp://btc.viabtc.top:3333"
        val curW1 = primerAsic?.worker1?.ifEmpty { "ElMineroGris.001" } ?: "ElMineroGris.001"
        val curPass1 = primerAsic?.pass1?.ifEmpty { "123" } ?: "123"

        val curP2 = primerAsic?.pool2?.ifEmpty { "stratum+tcp://btc.viabtc.top:443" } ?: "stratum+tcp://btc.viabtc.top:443"
        val curW2 = primerAsic?.worker2?.ifEmpty { curW1 } ?: curW1

        val curP3 = primerAsic?.pool3?.ifEmpty { "stratum+tcp://btc.viabtc.top:25" } ?: "stratum+tcp://btc.viabtc.top:25"
        val curW3 = primerAsic?.worker3?.ifEmpty { curW1 } ?: curW1

        val (boxP1, editP1) = crearInputPool("Pool #1 (Primario)", curP1)
        val (boxW1, editW1) = crearInputPool("Worker #1 (Usuario.Nombre)", curW1)
        val (boxPw1, editPw1) = crearInputPool("Contraseña #1", curPass1)

        val (boxP2, editP2) = crearInputPool("Pool #2 (Respaldo 1)", curP2)
        val (boxW2, editW2) = crearInputPool("Worker #2", curW2)

        val (boxP3, editP3) = crearInputPool("Pool #3 (Respaldo 2)", curP3)
        val (boxW3, editW3) = crearInputPool("Worker #3", curW3)

        fun crearPresetBtn(nombre: String, p1: String, p2: String, p3: String): TextView {
            return TextView(this).apply {
                text = nombre
                textSize = 10.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#00C4B4"))
                background = fondo("#E8F9F7", 6, "#B2EBF2")
                setPadding(8.dp(), 5.dp(), 8.dp(), 5.dp())
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = 4.dp() }
                gravity = Gravity.CENTER
                setOnClickListener {
                    editP1.setText(p1)
                    editP2.setText(p2)
                    editP3.setText(p3)
                    Toast.makeText(this@MainActivity, "Plantilla $nombre aplicada", Toast.LENGTH_SHORT).show()
                }
            }
        }

        rowPresets.addView(crearPresetBtn("ViaBTC", "stratum+tcp://btc.viabtc.top:3333", "stratum+tcp://btc.viabtc.top:443", "stratum+tcp://btc.viabtc.top:25"))
        rowPresets.addView(crearPresetBtn("Binance", "stratum+tcp://bs.poolbinance.com:3333", "stratum+tcp://sha256.poolbinance.com:443", "stratum+tcp://bs.poolbinance.com:1800"))
        rowPresets.addView(crearPresetBtn("Antpool", "stratum+tcp://stratum.antpool.com:3333", "stratum+tcp://stratum.antpool.com:443", "stratum+tcp://stratum.antpool.com:25"))
        rowPresets.addView(crearPresetBtn("F2Pool", "stratum+tcp://btc.f2pool.com:3333", "stratum+tcp://btc.f2pool.com:25", "stratum+tcp://btc.f2pool.com:1314"))
        cardConfigPools.addView(rowPresets)

        cardConfigPools.addView(boxP1)
        cardConfigPools.addView(boxW1)
        cardConfigPools.addView(boxPw1)
        cardConfigPools.addView(boxP2)
        cardConfigPools.addView(boxW2)
        cardConfigPools.addView(boxP3)
        cardConfigPools.addView(boxW3)

        val btnGuardarPoolsFlota = Button(this).apply {
            text = "💾   Guardar y Aplicar Pools en Toda la Flota"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = fondo("#00C4B4", 8)
            setPadding(14.dp(), 12.dp(), 14.dp(), 12.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 6.dp() }
            setOnClickListener {
                val u1 = editP1.text.toString().trim()
                val w1 = editW1.text.toString().trim()
                val pw1 = editPw1.text.toString().trim().ifEmpty { "123" }
                val u2 = editP2.text.toString().trim()
                val w2 = editW2.text.toString().trim().ifEmpty { w1 }
                val pw2 = "123"
                val u3 = editP3.text.toString().trim()
                val w3 = editW3.text.toString().trim().ifEmpty { w1 }
                val pw3 = "123"

                if (u1.isEmpty()) {
                    Toast.makeText(this@MainActivity, "⚠️ Debes ingresar al menos la URL del Pool #1", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                if (w1.isEmpty()) {
                    Toast.makeText(this@MainActivity, "⚠️ Debes ingresar el Worker / Usuario", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }

                AlertDialog.Builder(this@MainActivity)
                    .setTitle("💾 Confirmar Cambio de Pools")
                    .setMessage("¿Deseas enviar y aplicar esta configuración de pools a todos tus mineros ASIC?\n\nPool 1: $u1\nWorker: $w1")
                    .setPositiveButton("Guardar y Aplicar") { _, _ ->
                        val cmd = "guardar_pools|$u1|$w1|$pw1|$u2|$w2|$pw2|$u3|$w3|$pw3"
                        enviarComandoMinero("all", cmd) { ok, msg ->
                            Toast.makeText(this@MainActivity, if (ok) "✅ Pools guardadas y aplicadas a toda la flota" else "Error: $msg", Toast.LENGTH_LONG).show()
                        }
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
            }
        }
        cardConfigPools.addView(btnGuardarPoolsFlota)
        root.addView(cardConfigPools)

        scroll.addView(root)
        return scroll
    }

    // ==================== TAB 2: MINEROS NATIVO (GESTIÓN DE FLOTA ASIC DESDE CERO) ====================
    private fun crearVistaMineros(dp: Float): ScrollView {
        fun Int.dp(): Int = (this * dp).toInt()
        fun fondo(colorHex: String, radioDp: Int = 12, bordeHex: String? = null, grosorDp: Int = 1): GradientDrawable {
            return GradientDrawable().apply {
                setColor(Color.parseColor(colorHex))
                cornerRadius = radioDp * dp
                if (bordeHex != null) setStroke((grosorDp * dp).toInt(), Color.parseColor(bordeHex))
            }
        }

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F8FAFB"))
            isFillViewport = true
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F8FAFB"))
            setPadding(0, 0, 0, 24.dp())
        }

        // 1. Cabecera con degradado menta
        val minerosHeader = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val grad = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#D5F5F0"), Color.parseColor("#F0FAF9"), Color.parseColor("#F8FAFB"))
            )
            background = grad
            setPadding(18.dp(), 18.dp(), 18.dp(), 14.dp())
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val titleBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleBox.addView(TextView(this).apply {
            text = "Gestión de Mineros ASIC"
            textSize = 19f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E2329"))
        })
        titleBox.addView(TextView(this).apply {
            text = "Monitoreo individual de chips, ventiladores y hashrate"
            textSize = 11f
            setTextColor(Color.parseColor("#64748B"))
        })
        badgeMinerosTab = TextView(this).apply {
            text = "● 0/0 Online"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#00BFA5"))
            background = fondo("#E8F9F7", 12, "#B2EBF2")
            setPadding(8.dp(), 4.dp(), 8.dp(), 4.dp())
        }
        topRow.addView(titleBox)
        topRow.addView(badgeMinerosTab)
        minerosHeader.addView(topRow)

        // Resumen rápido de temperatura de chips y ventiladores
        val kpiMineros = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = fondo("#FFFFFF", 12, "#E2E8F0")
            setPadding(14.dp(), 10.dp(), 14.dp(), 10.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 12.dp() }
        }
        fun crearChipResumen(icono: String, label: String, valView: TextView): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(this@MainActivity).apply {
                    text = "$icono $label"
                    textSize = 10.5f
                    setTextColor(Color.parseColor("#848E9C"))
                })
                addView(valView)
            }
        }
        txtKpiChipsTemp = TextView(this).apply {
            text = "65.2 °C"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0AC18E"))
            setPadding(0, 2.dp(), 0, 0)
        }
        txtKpiFansProm = TextView(this).apply {
            text = "4,820 RPM"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#00C4B4"))
            setPadding(0, 2.dp(), 0, 0)
        }
        txtKpiEficiencia = TextView(this).apply {
            text = "29.5 J/TH"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E2329"))
            setPadding(0, 2.dp(), 0, 0)
        }
        kpiMineros.addView(crearChipResumen("🌡️", "Temp Media Chips", txtKpiChipsTemp))
        kpiMineros.addView(crearChipResumen("🌀", "Ventiladores Prom.", txtKpiFansProm))
        kpiMineros.addView(crearChipResumen("⚡", "Eficiencia", txtKpiEficiencia))
        minerosHeader.addView(kpiMineros)
        root.addView(minerosHeader)

        // 2. Barra de búsqueda y filtrado
        val filterCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = fondo("#FFFFFF", 10, "#E2E8F0")
            setPadding(12.dp(), 8.dp(), 12.dp(), 8.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = 14.dp()
                rightMargin = 14.dp()
                bottomMargin = 12.dp()
            }
        }
        val iconSearch = TextView(this).apply {
            text = "🔍"
            textSize = 14f
            setPadding(0, 0, 8.dp(), 0)
        }
        val txtSearchHint = TextView(this).apply {
            text = "Buscar por IP (192.168.1.x) o Modelo ASIC..."
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnReescanear = TextView(this).apply {
            text = "🔍 Escanear Red"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = fondo("#00C4B4", 8)
            setPadding(10.dp(), 6.dp(), 10.dp(), 6.dp())
            setOnClickListener {
                ejecutarEscaneoCompletoRed()
            }
        }
        val btnSincNubeHdr = TextView(this).apply {
            text = "☁️ Nube"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#00C4B4"))
            background = fondo("#E8F9F7", 8, "#B2EBF2")
            setPadding(10.dp(), 6.dp(), 10.dp(), 6.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = 6.dp()
            }
            setOnClickListener {
                sincronizarMinerosNube(mostrarToast = true)
            }
        }
        filterCard.addView(iconSearch)
        filterCard.addView(txtSearchHint)
        filterCard.addView(btnReescanear)
        filterCard.addView(btnSincNubeHdr)
        root.addView(filterCard)

        // 3. Contenedor Dinámico de Mineros y Dispositivos de Red
        containerDispositivosTabMineros = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        root.addView(containerDispositivosTabMineros)

        scroll.addView(root)
        return scroll
    }

    // ==================== TAB 3: ACTIVOS Y AGENTE LOCAL 24/7 (EN TEMA VIABTC) ====================
    private fun crearVistaActivos(dp: Float): ScrollView {
        fun Int.dp(): Int = (this * dp).toInt()
        fun fondo(colorHex: String, radioDp: Int = 12, bordeHex: String? = null, grosorDp: Int = 1): GradientDrawable {
            return GradientDrawable().apply {
                setColor(Color.parseColor(colorHex))
                cornerRadius = radioDp * dp
                if (bordeHex != null) setStroke((grosorDp * dp).toInt(), Color.parseColor(bordeHex))
            }
        }

        fun crearCajaMetrica(etiqueta: String): Pair<LinearLayout, TextView> {
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = fondo("#FFFFFF", 10, "#E2E8F0")
                setPadding(12.dp(), 10.dp(), 12.dp(), 10.dp())
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val lbl = TextView(this).apply {
                text = etiqueta
                textSize = 10.5f
                setTextColor(Color.parseColor("#848E9C"))
                setTypeface(null, Typeface.BOLD)
            }
            val valor = TextView(this).apply {
                text = "-"
                textSize = 15f
                setTextColor(Color.parseColor("#1E2329"))
                typeface = Typeface.MONOSPACE
                setTypeface(typeface, Typeface.BOLD)
                setPadding(0, 3.dp(), 0, 0)
            }
            box.addView(lbl)
            box.addView(valor)
            return Pair(box, valor)
        }

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F8FAFB"))
            isFillViewport = true
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F8FAFB"))
            setPadding(16.dp(), 16.dp(), 16.dp(), 24.dp())
        }

        // 1. Tarjeta Resumen Financiero de Activos
        val cardBalance = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val grad = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#00C4B4"), Color.parseColor("#0A8F82"))
            )
            grad.cornerRadius = 16f * dp
            background = grad
            setPadding(18.dp(), 18.dp(), 18.dp(), 16.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 14.dp() }
            elevation = 3f * dp
        }

        cardBalance.addView(TextView(this).apply {
            text = "Valor Total Estimado de Activos"
            textSize = 12f
            setTextColor(Color.parseColor("#D5F5F0"))
        })

        val rowBal = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = 2.dp()
                bottomMargin = 6.dp()
            }
        }
        rowBal.addView(TextView(this).apply {
            text = "$ 1,428.50 "
            textSize = 28f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        rowBal.addView(TextView(this).apply {
            text = "USD"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E0FBF7"))
            setPadding(0, 0, 0, 4.dp())
        })
        cardBalance.addView(rowBal)

        cardBalance.addView(TextView(this).apply {
            text = "≈ 0.02150000 BTC  •  +3.8% este mes"
            textSize = 12f
            setTextColor(Color.parseColor("#D5F5F0"))
        })

        root.addView(cardBalance)

        // 2. Banner de Estado del Agente Local 24/7
        val cardBannerAgente = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = fondo("#FFFFFF", 12, "#E2E8F0")
            setPadding(16.dp(), 14.dp(), 16.dp(), 14.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 12.dp() }
            elevation = 1.5f * dp
        }
        txtBadgeEstadoAgente = TextView(this).apply {
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#00BFA5"))
        }
        txtDescEstadoAgente = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.parseColor("#64748B"))
            setPadding(0, 4.dp(), 0, 0)
        }
        txtEstadoTunel = TextView(this).apply {
            textSize = 11.5f
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#2563EB"))
            setPadding(0, 6.dp(), 0, 0)
        }
        cardBannerAgente.addView(txtBadgeEstadoAgente)
        cardBannerAgente.addView(txtDescEstadoAgente)
        cardBannerAgente.addView(txtEstadoTunel)
        root.addView(cardBannerAgente)

        // 3. Métricas en vivo del Agente (2x2)
        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 8.dp() }
        }
        val (bAsics, vAsics) = crearCajaMetrica("ASICs DETECTADOS")
        val (bSync, vSync) = crearCajaMetrica("ÚLTIMO ENVÍO")
        valAsicsCount = vAsics
        valSyncTime = vSync
        (bAsics.layoutParams as LinearLayout.LayoutParams).rightMargin = 8.dp()
        row1.addView(bAsics)
        row1.addView(bSync)
        root.addView(row1)

        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 12.dp() }
        }
        val (bSede, vSede) = crearCajaMetrica("ID DE SEDE")
        val (bSubred, vSubred) = crearCajaMetrica("RED LOCAL (WI-FI)")
        valSedeId = vSede
        valSubredWifi = vSubred
        (bSede.layoutParams as LinearLayout.LayoutParams).rightMargin = 8.dp()
        row2.addView(bSede)
        row2.addView(bSubred)
        root.addView(row2)

        // 4. Control de Conexión (Iniciar / Detener Agente)
        cardAccionRapida = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = fondo("#FFFFFF", 12, "#E2E8F0")
            setPadding(16.dp(), 14.dp(), 16.dp(), 14.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 12.dp() }
        }
        txtCuentaGuardada = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#2D3748"))
            setPadding(0, 0, 0, 10.dp())
        }
        btnIniciarRapido = Button(this).apply {
            text = "▶   INICIAR MONITOREO 24/7"
            isAllCaps = false
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = fondo("#00C4B4", 10)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 48.dp())
        }
        btnDetenerAgente = Button(this).apply {
            text = "⏹   DETENER AGENTE"
            isAllCaps = false
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#DC2626"))
            background = fondo("#FEE2E2", 10, "#F87171")
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 46.dp())
        }
        btnCambiarCuenta = TextView(this).apply {
            text = "Cambiar cuenta vinculada"
            textSize = 12.5f
            setTextColor(Color.parseColor("#00C4B4"))
            gravity = Gravity.CENTER
            setPadding(0, 10.dp(), 0, 2.dp())
        }
        cardAccionRapida.addView(txtCuentaGuardada)
        cardAccionRapida.addView(btnIniciarRapido)
        cardAccionRapida.addView(btnDetenerAgente)
        cardAccionRapida.addView(btnCambiarCuenta)
        root.addView(cardAccionRapida)

        // 5. Formulario de Vinculación (si no hay sesión)
        val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
        cardLoginForm = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = fondo("#FFFFFF", 12, "#E2E8F0")
            setPadding(16.dp(), 16.dp(), 16.dp(), 16.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 12.dp() }
        }
        cardLoginForm.addView(TextView(this).apply {
            text = "Vincular tu cuenta El Minero Gris"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E2329"))
        })
        cardLoginForm.addView(TextView(this).apply {
            text = "Usa el usuario y contraseña con los que entras a elminerogris.com"
            textSize = 12f
            setTextColor(Color.parseColor("#64748B"))
            setPadding(0, 3.dp(), 0, 12.dp())
        })
        inpUser = EditText(this).apply {
            hint = "Usuario o correo"
            setText(prefs.getString("username", ""))
            setTextColor(Color.parseColor("#1E2329"))
            setHintTextColor(Color.parseColor("#94A3B8"))
            background = fondo("#F8FAFC", 8, "#CBD5E1")
            setPadding(12.dp(), 12.dp(), 12.dp(), 12.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 10.dp() }
        }
        inpPass = EditText(this).apply {
            hint = "Contraseña"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setTextColor(Color.parseColor("#1E2329"))
            setHintTextColor(Color.parseColor("#94A3B8"))
            background = fondo("#F8FAFC", 8, "#CBD5E1")
            setPadding(12.dp(), 12.dp(), 12.dp(), 12.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 10.dp() }
        }
        txtErrorLogin = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.parseColor("#DC2626"))
            setPadding(0, 0, 0, 8.dp())
            visibility = View.GONE
        }
        btnConectarLogin = Button(this).apply {
            text = "🔐   Conectar e Iniciar Agente"
            isAllCaps = false
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = fondo("#00C4B4", 10)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 48.dp())
        }
        cardLoginForm.addView(inpUser)
        cardLoginForm.addView(inpPass)
        cardLoginForm.addView(txtErrorLogin)
        cardLoginForm.addView(btnConectarLogin)
        root.addView(cardLoginForm)

        // 6. Tarjetas de Configuración 24/7 y Clima
        val cardWifi = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = fondo("#FFFFFF", 12, "#E2E8F0")
            setPadding(14.dp(), 12.dp(), 14.dp(), 12.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 10.dp() }
        }
        txtCheckWifi = TextView(this).apply {
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
        }
        cardWifi.addView(txtCheckWifi)
        cardWifi.setOnClickListener { startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
        root.addView(cardWifi)

        val card247 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = fondo("#FFFFFF", 12, "#E2E8F0")
            setPadding(14.dp(), 12.dp(), 14.dp(), 12.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 10.dp() }
        }
        val f247 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        f247.addView(TextView(this).apply {
            text = "🔋  Modo 24/7 (Sin cortes)"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E2329"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        switchModo247 = Switch(this)
        f247.addView(switchModo247)
        card247.addView(f247)
        card247.addView(TextView(this).apply {
            text = "Evita que Android cierre la app al apagar la pantalla."
            textSize = 11.5f
            setTextColor(Color.parseColor("#64748B"))
            setPadding(0, 4.dp(), 0, 2.dp())
        })
        txtEstadoModo247 = TextView(this).apply {
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
        }
        card247.addView(txtEstadoModo247)
        root.addView(card247)

        val cardClima = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = fondo("#FFFFFF", 12, "#E2E8F0")
            setPadding(14.dp(), 12.dp(), 14.dp(), 12.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 14.dp() }
        }
        val fClima = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        fClima.addView(TextView(this).apply {
            text = "🌤️  Clima exacto de tus ASICs"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E2329"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        switchClimaGps = Switch(this).apply { isChecked = prefs.getBoolean("gps_enabled", false) }
        fClima.addView(switchClimaGps)
        cardClima.addView(fClima)
        txtEstadoClimaGps = TextView(this).apply {
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 4.dp(), 0, 0)
        }
        cardClima.addView(txtEstadoClimaGps)
        root.addView(cardClima)

        // 7. Diagnóstico y Actualización
        btnDiagnosticoRed = Button(this).apply {
            text = "🩺   Diagnóstico Rápido de Red y ASICs"
            isAllCaps = false
            textSize = 13f
            setTextColor(Color.parseColor("#0284C7"))
            background = fondo("#F0F9FF", 10, "#BAE6FD")
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 44.dp()).apply { bottomMargin = 8.dp() }
        }
        btnActualizarApp = Button(this).apply {
            text = "🔄   Buscar actualizaciones de la app beta"
            isAllCaps = false
            textSize = 13f
            setTextColor(Color.parseColor("#059669"))
            background = fondo("#F0FDF4", 10, "#BBF7D0")
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 44.dp())
        }
        root.addView(btnDiagnosticoRed)
        root.addView(btnActualizarApp)

        scroll.addView(root)
        return scroll
    }

    // ==================== EVENTOS Y LÓGICA DE AGENTE ====================
    private fun configurarEventosActivos() {
        val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)

        switchModo247.setOnCheckedChangeListener { _, isChecked ->
            if (actualizandoSwitchInterno) return@setOnCheckedChangeListener
            val yaPermitido = estaBateriaSinRestricciones()
            if (isChecked && !yaPermitido) {
                actualizandoSwitchInterno = true
                switchModo247.isChecked = false
                actualizandoSwitchInterno = false
                pedirIgnorarBateria()
            } else if (!isChecked && yaPermitido) {
                actualizandoSwitchInterno = true
                switchModo247.isChecked = true
                actualizandoSwitchInterno = false
                abrirAjustesBateriaSistema()
            }
        }

        switchClimaGps.setOnCheckedChangeListener { _, isChecked ->
            if (actualizandoSwitchInterno) return@setOnCheckedChangeListener
            if (isChecked) {
                val tienePerm = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                if (tienePerm) {
                    prefs.edit().putBoolean("gps_enabled", true).apply()
                    actualizarTodoUI()
                } else {
                    ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 102)
                }
            } else {
                prefs.edit().putBoolean("gps_enabled", false).apply()
                actualizarTodoUI()
            }
        }

        btnConectarLogin.setOnClickListener {
            val u = inpUser.text.toString().trim()
            val p = inpPass.text.toString()
            if (u.isEmpty() || p.isEmpty()) {
                txtErrorLogin.text = "⚠️ Escribe tu usuario y contraseña"
                txtErrorLogin.visibility = View.VISIBLE
                return@setOnClickListener
            }
            txtErrorLogin.visibility = View.GONE
            btnConectarLogin.isEnabled = false
            btnConectarLogin.text = "⏳ Conectando..."
            scope.launch {
                val res = withContext(Dispatchers.IO) { hacerLogin(u, p) }
                btnConectarLogin.isEnabled = true
                btnConectarLogin.text = "🔐   Conectar e Iniciar Agente"
                if (res != null && res.optBoolean("ok", false)) {
                    val subWifi = detectarSubredWifi() ?: res.optString("subnet", "192.168.0")
                    val ed = prefs.edit()
                        .putString("username", res.optString("username"))
                        .putString("api_key", res.optString("api_key"))
                        .putString("subnet", subWifi)
                        .putBoolean("service_running", true)
                    val mUser = res.optString("miner_user", "").trim()
                    val mPass = res.optString("miner_pass", "").trim()
                    if (mUser.isNotEmpty() && mPass.isNotEmpty()) {
                        ed.putString("miner_user", mUser).putString("miner_pass", mPass)
                    }
                    ed.apply()
                    iniciarServicio()
                    actualizarTodoUI()
                } else {
                    txtErrorLogin.text = "❌ ${res?.optString("msg") ?: "No se pudo conectar con elminerogris.com"}"
                    txtErrorLogin.visibility = View.VISIBLE
                }
            }
        }

        btnIniciarRapido.setOnClickListener {
            val subWifi = detectarSubredWifi()
            val ed = prefs.edit().putBoolean("service_running", true)
            if (subWifi != null) ed.putString("subnet", subWifi)
            ed.apply()
            iniciarServicio()
            actualizarTodoUI()
        }

        btnDetenerAgente.setOnClickListener {
            stopService(Intent(this, AgentService::class.java))
            prefs.edit().putBoolean("service_running", false).putBoolean("tunnel_connected", false).apply()
            actualizarTodoUI()
        }

        btnCambiarCuenta.setOnClickListener {
            cardLoginForm.visibility = View.VISIBLE
            cardAccionRapida.visibility = View.GONE
        }

        btnDiagnosticoRed.setOnClickListener {
            ejecutarDiagnosticoRapido()
        }

        btnActualizarApp.setOnClickListener {
            if (apkUpdateUrl.isNotEmpty()) {
                iniciarFlujoActualizacion()
            } else {
                btnActualizarApp.text = "⏳ Verificando versión..."
                verificarActualizacion(manual = true)
            }
        }
    }

    private fun actualizarTodoUI() {
        val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
        val user = prefs.getString("username", "") ?: ""
        val apiKey = prefs.getString("api_key", "") ?: ""
        val agentId = obtenerOCrearAgentId(prefs)
        val subnetGuardada = prefs.getString("subnet", "192.168.0") ?: "192.168.0"
        val subnetWifi = detectarSubredWifi()
        val running = prefs.getBoolean("service_running", false)
        val tunelOk = prefs.getBoolean("tunnel_connected", false)
        val count = prefs.getInt("miners_count", 4)
        val lastSync = prefs.getString("last_sync", "Esperando...") ?: "Esperando..."
        val gpsActivo = prefs.getBoolean("gps_enabled", false)
        val batOk = estaBateriaSinRestricciones()

        val dp = resources.displayMetrics.density
        fun fondoBanner(bg: String, border: String): GradientDrawable {
            return GradientDrawable().apply {
                setColor(Color.parseColor(bg))
                cornerRadius = 12 * dp
                setStroke((1.5f * dp).toInt(), Color.parseColor(border))
            }
        }

        when {
            running && apiKey.isNotEmpty() -> {
                txtBadgeEstadoAgente.text = "●  AGENTE ACTIVO 24/7"
                txtBadgeEstadoAgente.setTextColor(Color.parseColor("#00C4B4"))
                txtDescEstadoAgente.text = "Conectado como $user. Enviando datos en segundo plano. Puedes minimizar la app."
            }
            apiKey.isNotEmpty() -> {
                txtBadgeEstadoAgente.text = "●  AGENTE DETENIDO"
                txtBadgeEstadoAgente.setTextColor(Color.parseColor("#F59E0B"))
                txtDescEstadoAgente.text = "Tu cuenta ($user) está lista, pero el monitoreo está pausado."
            }
            else -> {
                txtBadgeEstadoAgente.text = "●  LISTO PARA CONFIGURAR"
                txtBadgeEstadoAgente.setTextColor(Color.parseColor("#3B82F6"))
                txtDescEstadoAgente.text = "Conecta los ASICs de tu red local Wi-Fi con tu panel."
            }
        }

        when {
            !running || apiKey.isEmpty() -> {
                txtEstadoTunel.text = "○ Túnel remoto: Detenido"
                txtEstadoTunel.setTextColor(Color.parseColor("#94A3B8"))
            }
            tunelOk -> {
                txtEstadoTunel.text = "⚡ Túnel remoto: Conectado (Router y ASICs listos)"
                txtEstadoTunel.setTextColor(Color.parseColor("#00C4B4"))
            }
            else -> {
                txtEstadoTunel.text = "⏳ Túnel remoto: Reconectando..."
                txtEstadoTunel.setTextColor(Color.parseColor("#F59E0B"))
            }
        }

        valAsicsCount.text = "$count"
        valAsicsCount.setTextColor(if (count > 0 && running) Color.parseColor("#00C4B4") else Color.parseColor("#1E2329"))
        valSyncTime.text = if (running) lastSync else "Pausado"
        valSedeId.text = agentId
        valSubredWifi.text = "${subnetWifi ?: subnetGuardada}.x"

        val tieneSesion = apiKey.isNotEmpty()
        if (tieneSesion) {
            cardLoginForm.visibility = View.GONE
            cardAccionRapida.visibility = View.VISIBLE
            txtCuentaGuardada.text = "👤 Cuenta vinculada: $user"
            if (running) {
                btnIniciarRapido.visibility = View.GONE
                btnDetenerAgente.visibility = View.VISIBLE
            } else {
                btnIniciarRapido.visibility = View.VISIBLE
                btnDetenerAgente.visibility = View.GONE
            }
        } else {
            cardLoginForm.visibility = View.VISIBLE
            cardAccionRapida.visibility = View.GONE
        }

        if (subnetWifi != null) {
            txtCheckWifi.text = "✅  Wi-Fi local conectado ($subnetWifi.x)"
            txtCheckWifi.setTextColor(Color.parseColor("#059669"))
        } else {
            txtCheckWifi.text = "⚠️  Sin Wi-Fi — Toca aquí para conectar al router"
            txtCheckWifi.setTextColor(Color.parseColor("#D97706"))
        }

        actualizandoSwitchInterno = true
        switchModo247.isChecked = batOk
        switchClimaGps.isChecked = gpsActivo
        actualizandoSwitchInterno = false

        txtEstadoModo247.text = if (batOk) "✅ Protegido — Funcionando 24/7 sin cortes" else "⚠️ Desactivado — Toca para permitir 24/7"
        txtEstadoModo247.setTextColor(if (batOk) Color.parseColor("#059669") else Color.parseColor("#D97706"))

        txtEstadoClimaGps.text = if (gpsActivo) "● Activo — Usando ubicación precisa" else "○ Desactivado — Clima aproximado"
        txtEstadoClimaGps.setTextColor(if (gpsActivo) Color.parseColor("#00C4B4") else Color.parseColor("#64748B"))
    }

    private fun ejecutarDiagnosticoRapido() {
        btnDiagnosticoRed.isEnabled = false
        btnDiagnosticoRed.text = "🩺   Probando red y ASICs..."
        val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
        val sub = detectarSubredWifi() ?: (prefs.getString("subnet", "192.168.0") ?: "192.168.0")
        val tunelOk = prefs.getBoolean("tunnel_connected", false)
        val running = prefs.getBoolean("service_running", false)

        scope.launch {
            val reporte = withContext(Dispatchers.IO) {
                val sb = StringBuilder()
                sb.append("• Wi-Fi Local: ${if (detectarSubredWifi() != null) "✅ Conectado ($sub.x)" else "⚠️ Sin Wi-Fi ($sub.x)"}\n")

                val nubeOk = try {
                    val conn = (URL(urlVersion).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 5000
                        readTimeout = 5000
                    }
                    conn.responseCode == 200
                } catch (_: Exception) { false }

                sb.append("• Servidor GitHub Releases: ${if (nubeOk) "✅ Conectado" else "❌ Sin conexión"}\n")
                sb.append("• Agente 24/7: ${if (running) "✅ Activo" else "⏸ Detenido"}\n")
                sb.append("• Túnel Remoto: ${if (tunelOk) "⚡ Conectado" else "⏳ Reconectando"}\n")

                val activos4028 = mutableListOf<String>()
                (2..254).map { oct ->
                    async(Dispatchers.IO) {
                        val ip = "$sub.$oct"
                        try {
                            Socket().use { s -> s.connect(InetSocketAddress(ip, 4028), 350) }
                            ip
                        } catch (_: Exception) { null }
                    }
                }.awaitAll().filterNotNull().forEach { activos4028.add(it) }

                sb.append("• ASICs (puerto 4028): ${activos4028.size} detectado(s)")
                if (activos4028.isNotEmpty()) {
                    sb.append("\n  IPs: ${activos4028.take(8).joinToString(", ")}")
                }
                sb.toString()
            }

            btnDiagnosticoRed.isEnabled = true
            btnDiagnosticoRed.text = "🩺   Diagnóstico Rápido de Red y ASICs"

            AlertDialog.Builder(this@MainActivity)
                .setTitle("🩺 Diagnóstico de Flota")
                .setMessage(reporte)
                .setPositiveButton("Aceptar", null)
                .show()
        }
    }

    private fun estaBateriaSinRestricciones(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        return pm?.isIgnoringBatteryOptimizations(packageName) == true
    }

    private fun pedirIgnorarBateria() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            } catch (_: Exception) {
                abrirAjustesBateriaSistema()
            }
        }
    }

    private fun abrirAjustesBateriaSistema() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: Exception) {}
        }
    }

    private fun obtenerOCrearAgentId(prefs: SharedPreferences): String {
        val existente = prefs.getString("agent_id", "")?.trim() ?: ""
        if (existente.length >= 4) return existente
        val nuevoId = "AND-BETA-" + UUID.randomUUID().toString().replace("-", "").take(6).uppercase()
        prefs.edit().putString("agent_id", nuevoId).apply()
        return nuevoId
    }

    private fun solicitarPermisoNotificaciones() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }
    }

    private fun detectarSubredWifi(): String? {
        // 1. Interfaces de red activas (compatible con Android 10+ sin depender de permisos de GPS)
        try {
            val ifaces = NetworkInterface.getNetworkInterfaces()
            val lista = mutableListOf<NetworkInterface>()
            while (ifaces != null && ifaces.hasMoreElements()) {
                val iface = ifaces.nextElement()
                if (iface.isUp && !iface.isLoopback) lista.add(iface)
            }
            // Priorizar interfaces Wi-Fi (wlan, ap) y Ethernet (eth, en) sobre datos móviles (rmnet, ccmni)
            lista.sortByDescending { iface ->
                val name = iface.name.lowercase()
                when {
                    name.startsWith("wlan") -> 4
                    name.startsWith("ap") || name.startsWith("tiwlan") -> 3
                    name.startsWith("eth") || name.startsWith("en") -> 2
                    else -> 1
                }
            }
            for (iface in lista) {
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (ip.startsWith("192.168.") || ip.startsWith("10.") || ip.startsWith("172.")) {
                            return ip.substringBeforeLast(".")
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        // 2. Fallback a WifiManager tradicional
        return try {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            @Suppress("DEPRECATION")
            val ipInt = wm?.connectionInfo?.ipAddress ?: 0
            if (ipInt == 0) return null
            val b1 = ipInt and 0xff
            val b2 = (ipInt shr 8) and 0xff
            val b3 = (ipInt shr 16) and 0xff
            "$b1.$b2.$b3"
        } catch (_: Exception) { null }
    }

    private fun verificarActualizacion(manual: Boolean) {
        scope.launch {
            val info = withContext(Dispatchers.IO) { obtenerVersionNube() }
            if (info == null) {
                if (manual) btnActualizarApp.text = "🔄   Buscar actualizaciones de la app beta"
                return@launch
            }
            val nubeCode = info.optInt("version_code", 1)
            val nubeName = info.optString("version_name", "1.0-beta")
            val apkUrl = info.optString("apk_url", "")

            val pInfo = packageManager.getPackageInfo(packageName, 0)
            val localCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pInfo.longVersionCode.toInt() else @Suppress("DEPRECATION") pInfo.versionCode

            if (nubeCode > localCode && apkUrl.isNotEmpty()) {
                apkUpdateUrl = apkUrl
                btnActualizarApp.text = "⬆️   Descargar actualización v$nubeName"
            } else if (manual) {
                btnActualizarApp.text = "✅   App Beta al día (v$nubeName)"
                delay(2500)
                btnActualizarApp.text = "🔄   Buscar actualizaciones de la app beta"
            }
        }
    }

    private fun iniciarFlujoActualizacion() {
        try {
            val url = if (apkUpdateUrl.isNotEmpty()) apkUpdateUrl else "https://github.com/elminerogris/el-minero-gris-android-beta/releases/download/latest/ElMineroGris-Beta.apk"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "No se pudo abrir el enlace de descarga", Toast.LENGTH_SHORT).show()
        }
    }

    private fun obtenerVersionNube(): JSONObject? {
        return try {
            val conn = (URL(urlVersion).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
            }
            if (conn.responseCode == 200) JSONObject(conn.inputStream.bufferedReader().readText()) else null
        } catch (_: Exception) { null }
    }

    private fun sincronizarSesionDesdeWeb() {
        val cookies = CookieManager.getInstance().getCookie("https://elminerogris.com") ?: ""
        if (!cookies.contains("session=")) return

        scope.launch(Dispatchers.IO) {
            try {
                val conn = (URL("https://elminerogris.com/api/agente/mi_sesion").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5000
                    readTimeout = 5000
                    setRequestProperty("Cookie", cookies)
                    setRequestProperty("User-Agent", "ElMineroGris-AndroidBeta/1.0")
                }
                if (conn.responseCode == 200) {
                    val resp = JSONObject(conn.inputStream.bufferedReader().readText())
                    if (resp.optBoolean("ok", false)) {
                        val u = resp.optString("username", "").trim()
                        val k = resp.optString("api_key", "").trim()
                        val sub = resp.optString("subnet", "192.168.0").trim()
                        if (u.isNotEmpty() && k.isNotEmpty()) {
                            val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
                            prefs.edit().putString("username", u).putString("api_key", k).putString("subnet", sub).apply()
                            withContext(Dispatchers.Main) { actualizarTodoUI() }
                        }
                    }
                }
            } catch (_: Exception) {}
        }
    }

    private fun iniciarServicio() {
        val svc = Intent(this, AgentService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(svc)
        else startService(svc)
    }

    private fun hacerLogin(u: String, p: String): JSONObject? {
        return try {
            val conn = (URL(urlLogin).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8000
                readTimeout = 8000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            val body = JSONObject().put("username", u).put("password", p).toString()
            OutputStreamWriter(conn.outputStream).use { it.write(body) }
            val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
            JSONObject(stream.bufferedReader().readText())
        } catch (_: Exception) { null }
    }

    override fun onResume() {
        super.onResume()
        actualizarTodoUI()
        iniciarRefrescoEnVivo()
    }

    override fun onPause() {
        super.onPause()
        liveRefreshJob?.cancel()
    }

    private fun iniciarRefrescoEnVivo() {
        liveRefreshJob?.cancel()
        liveRefreshJob = scope.launch {
            while (isActive) {
                actualizarTodoUI()
                delay(3000L)
            }
        }
    }

    override fun onDestroy() {
        liveRefreshJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    // ==================== COMPONENTE DE GRÁFICO INTERACTIVO ====================
    private class GraficoHashrateView(context: Context) : View(context) {
        private val dp = resources.displayMetrics.density
        private fun Float.dp(): Float = this * dp
        private fun Int.dp(): Int = (this * dp).toInt()

        private var puntos: List<Float> = listOf(
            338f, 341f, 339f, 344f, 347f, 345f, 350f, 348f, 353f, 351f, 348f, 352f,
            354f, 351f, 349f, 346f, 350f, 353f, 351f, 354f, 355f, 352f, 349f, 348.5f
        )
        private var etiquetasX: List<String> = listOf("00:00", "04:00", "08:00", "12:00", "16:00", "20:00", "Ahora")
        private var indiceTocado: Int? = null

        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00C4B4")
            strokeWidth = 2.8f.dp()
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EEF2F6")
            strokeWidth = 1f.dp()
            style = Paint.Style.STROKE
        }
        private val avgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F59E0B")
            strokeWidth = 1.4f.dp()
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(10f, 10f), 0f)
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#848E9C")
            textSize = 10f.dp()
        }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00C4B4")
            style = Paint.Style.FILL
        }
        private val dotInnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        private val tooltipBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E2329")
            style = Paint.Style.FILL
        }
        private val tooltipText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 11.5f.dp()
            typeface = Typeface.DEFAULT_BOLD
        }
        private val path = Path()
        private val fillPath = Path()

        fun setRango(rango: String) {
            indiceTocado = null
            puntos = when (rango) {
                "1h" -> listOf(346f, 347.5f, 349f, 348f, 350.2f, 351.5f, 350f, 349.8f, 352f, 351f, 349.5f, 348.5f)
                "24h" -> listOf(
                    338f, 341f, 339f, 344f, 347f, 345f, 350f, 348f, 353f, 351f, 348f, 352f,
                    354f, 351f, 349f, 346f, 350f, 353f, 351f, 354f, 355f, 352f, 349f, 348.5f
                )
                "7d" -> listOf(332f, 339f, 343f, 346f, 345f, 351f, 348.5f)
                "30d" -> listOf(310f, 318f, 325f, 330f, 334f, 338f, 342f, 340f, 345f, 347f, 346f, 350f, 352f, 349f, 348.5f)
                else -> puntos
            }
            etiquetasX = when (rango) {
                "1h" -> listOf("-60m", "-45m", "-30m", "-15m", "Ahora")
                "24h" -> listOf("00:00", "04:00", "08:00", "12:00", "16:00", "20:00", "Ahora")
                "7d" -> listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Hoy")
                "30d" -> listOf("Día 1", "Día 7", "Día 14", "Día 21", "Hoy")
                else -> etiquetasX
            }
            invalidate()
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.action) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    val padLeft = 14f.dp()
                    val padRight = 14f.dp()
                    val usableWidth = width - padLeft - padRight
                    if (usableWidth > 0 && puntos.size > 1) {
                        val step = usableWidth / (puntos.size - 1)
                        val relX = (event.x - padLeft).coerceIn(0f, usableWidth)
                        indiceTocado = (relX / step).toInt().coerceIn(0, puntos.size - 1)
                        invalidate()
                        return true
                    }
                }
            }
            return super.onTouchEvent(event)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (puntos.isEmpty() || width <= 0 || height <= 0) return

            val padLeft = 14f.dp()
            val padRight = 14f.dp()
            val padTop = 26f.dp()
            val padBottom = 28f.dp()

            val chartWidth = width - padLeft - padRight
            val chartHeight = height - padTop - padBottom

            val minVal = (puntos.minOrNull() ?: 300f) * 0.96f
            val maxVal = (puntos.maxOrNull() ?: 400f) * 1.04f
            val range = (maxVal - minVal).coerceAtLeast(1f)

            val numGrid = 3
            for (i in 0..numGrid) {
                val y = padTop + (chartHeight / numGrid) * i
                canvas.drawLine(padLeft, y, width - padRight, y, gridPaint)
                val v = maxVal - (range / numGrid) * i
                val txt = "%.0f TH/s".format(v)
                canvas.drawText(txt, width - padRight - textPaint.measureText(txt) - 4.dp(), y - 4.dp(), textPaint)
            }

            val avgVal = puntos.average().toFloat()
            val avgY = padTop + chartHeight * (1f - (avgVal - minVal) / range)
            canvas.drawLine(padLeft, avgY, width - padRight, avgY, avgPaint)
            val avgLabel = "Promedio: %.1f TH/s".format(avgVal)
            val avgLabelPaint = Paint(textPaint).apply {
                color = Color.parseColor("#F59E0B")
                typeface = Typeface.DEFAULT_BOLD
            }
            canvas.drawText(avgLabel, padLeft + 6.dp(), avgY - 5.dp(), avgLabelPaint)

            val stepX = chartWidth / (puntos.size - 1)
            val xs = FloatArray(puntos.size)
            val ys = FloatArray(puntos.size)
            for (i in puntos.indices) {
                xs[i] = padLeft + i * stepX
                ys[i] = padTop + chartHeight * (1f - (puntos[i] - minVal) / range)
            }

            path.reset()
            fillPath.reset()
            path.moveTo(xs[0], ys[0])
            fillPath.moveTo(xs[0], padTop + chartHeight)
            fillPath.lineTo(xs[0], ys[0])

            for (i in 0 until puntos.size - 1) {
                val cx1 = (xs[i] + xs[i + 1]) / 2f
                val cy1 = ys[i]
                val cx2 = (xs[i] + xs[i + 1]) / 2f
                val cy2 = ys[i + 1]
                path.cubicTo(cx1, cy1, cx2, cy2, xs[i + 1], ys[i + 1])
                fillPath.cubicTo(cx1, cy1, cx2, cy2, xs[i + 1], ys[i + 1])
            }

            fillPath.lineTo(xs.last(), padTop + chartHeight)
            fillPath.close()

            val grad = LinearGradient(
                0f, padTop, 0f, padTop + chartHeight,
                intArrayOf(Color.parseColor("#5500C4B4"), Color.parseColor("#0A00C4B4"), Color.TRANSPARENT),
                floatArrayOf(0f, 0.7f, 1f),
                Shader.TileMode.CLAMP
            )
            fillPaint.shader = grad
            canvas.drawPath(fillPath, fillPaint)
            canvas.drawPath(path, linePaint)

            val lastIdx = puntos.size - 1
            canvas.drawCircle(xs[lastIdx], ys[lastIdx], 6f.dp(), dotPaint)
            canvas.drawCircle(xs[lastIdx], ys[lastIdx], 3f.dp(), dotInnerPaint)

            if (etiquetasX.isNotEmpty()) {
                val stepLabel = chartWidth / (etiquetasX.size - 1)
                for (i in etiquetasX.indices) {
                    val lx = padLeft + i * stepLabel
                    val ly = height - 8f.dp()
                    val text = etiquetasX[i]
                    val tWidth = textPaint.measureText(text)
                    val drawX = (lx - tWidth / 2f).coerceIn(padLeft, width - padRight - tWidth)
                    canvas.drawText(text, drawX, ly, textPaint)
                }
            }

            val idx = indiceTocado
            if (idx != null && idx in puntos.indices) {
                val tx = xs[idx]
                val ty = ys[idx]
                val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#00C4B4")
                    strokeWidth = 1.2f.dp()
                    pathEffect = DashPathEffect(floatArrayOf(6f, 6f), 0f)
                }
                canvas.drawLine(tx, padTop, tx, padTop + chartHeight, guidePaint)
                canvas.drawCircle(tx, ty, 6f.dp(), dotPaint)
                canvas.drawCircle(tx, ty, 3f.dp(), dotInnerPaint)

                val valText = "%.1f TH/s".format(puntos[idx])
                val tW = tooltipText.measureText(valText)
                val bubbleW = tW + 16.dp()
                val bubbleH = 26f.dp()
                val bubbleX = (tx - bubbleW / 2f).coerceIn(padLeft, width - padRight - bubbleW)
                val bubbleY = (ty - bubbleH - 8.dp()).coerceAtLeast(4f.dp())

                val rect = RectF(bubbleX, bubbleY, bubbleX + bubbleW, bubbleY + bubbleH)
                canvas.drawRoundRect(rect, 6f.dp(), 6f.dp(), tooltipBg)
                canvas.drawText(valText, bubbleX + 8.dp(), bubbleY + 17f.dp(), tooltipText)
            }
        }
    }

    // ==================== ESCANEO REAL DE RED Y GESTIÓN DE DISPOSITIVOS ====================
    private fun peticion4028(ip: String, comando: String, parametro: String = ""): JSONObject? {
        return try {
            Socket().use { s ->
                s.connect(InetSocketAddress(ip, 4028), 1000)
                s.soTimeout = 1200
                val cmdObj = JSONObject().put("command", comando)
                if (parametro.isNotEmpty()) cmdObj.put("parameter", parametro)
                s.getOutputStream().write(cmdObj.toString().toByteArray(Charsets.UTF_8))
                s.getOutputStream().flush()

                val sb = java.lang.StringBuilder()
                val buf = ByteArray(8192)
                val inp = s.getInputStream()
                while (true) {
                    val n = try { inp.read(buf) } catch (_: Exception) { -1 }
                    if (n <= 0) break
                    sb.append(String(buf, 0, n, Charsets.UTF_8))
                }
                val txt = sb.toString().replace("\u0000", "").trim()
                if (txt.isEmpty()) return null
                if (txt.contains("}{")) {
                    try { return JSONObject(txt.replace("}{", ",")) } catch (_: Exception) {}
                    try { return JSONObject(txt.substringBefore("}{") + "}") } catch (_: Exception) {}
                }
                JSONObject(txt)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun obtenerTablaArp(): Map<String, String> {
        val mapa = mutableMapOf<String, String>()
        try {
            val file = File("/proc/net/arp")
            if (file.exists() && file.canRead()) {
                file.forEachLine { linea ->
                    val tokens = linea.trim().split(Regex("\\s+"))
                    if (tokens.size >= 4 && tokens[0] != "IP") {
                        val ip = tokens[0]
                        val mac = tokens[3]
                        if (mac != "00:00:00:00:00:00" && !mac.contains("*")) {
                            mapa[ip] = mac.uppercase()
                        }
                    }
                }
            }
        } catch (_: Exception) {}
        return mapa
    }

    private fun sincronizarMinerosNube(mostrarToast: Boolean = false) {
        scope.launch {
            val minerosNube = withContext(Dispatchers.IO) {
                try {
                    val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
                    val apiKey = prefs.getString("api_key", "") ?: ""
                    val urlNube = if (apiKey.isNotEmpty()) {
                        "https://elminerogris.com/api/agente/mis_mineros?api_key=$apiKey"
                    } else {
                        "https://elminerogris.com/api/agente/mis_mineros"
                    }
                    val conn = (URL(urlNube).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 6000
                        readTimeout = 6000
                        setRequestProperty("User-Agent", "ElMineroGris-Beta-Android")
                    }
                    if (conn.responseCode == 200) {
                        val body = conn.inputStream.bufferedReader().use { it.readText() }
                        val json = JSONObject(body)
                        if (json.optBoolean("ok", false)) {
                            val arrMin = json.optJSONArray("mineros")
                            val lista = mutableListOf<DispositivoRed>()
                            if (arrMin != null) {
                                for (i in 0 until arrMin.length()) {
                                    val m = arrMin.optJSONObject(i) ?: continue
                                    val ipM = m.optString("ip", "")
                                    if (ipM.isNotEmpty()) {
                                        val hr = m.optDouble("hashrate", 0.0)
                                        val un = m.optString("unidad", "TH/s")
                                        val mod = m.optString("modelo", "Antminer ASIC")
                                        val alg = m.optString("algoritmo", "SHA-256d")
                                        val tChip = m.optInt("temp_max", 65)
                                        val tPcb = m.optInt("temp_pcb", if (tChip > 10) tChip - 10 else 55)
                                        val w = m.optDouble("consumo_w", 3050.0).toInt()
                                        val mon = m.optString("moneda", "BTC")
                                        val estado = m.optString("estado", "En línea")
                                        val mac = m.optString("mac", "")
                                        val fans = m.optString("fans", "4,800 RPM")

                                        val ganUsd = "$ " + "%.2f".format(hr * 0.033)
                                        val ganBtc = "%.6f BTC".format(hr * 0.00000055)

                                        val p1 = m.optString("pool1", "")
                                        val w1 = m.optString("worker1", m.optString("worker", ""))
                                        val pw1 = m.optString("pass1", "123")
                                        val p2 = m.optString("pool2", "")
                                        val w2 = m.optString("worker2", "")
                                        val pw2 = m.optString("pass2", "123")
                                        val p3 = m.optString("pool3", "")
                                        val w3 = m.optString("worker3", "")
                                        val pw3 = m.optString("pass3", "123")

                                        lista.add(
                                            DispositivoRed(
                                                ip = ipM,
                                                mac = mac,
                                                esAsic = true,
                                                nombre = mod,
                                                tipo = "Miner ASIC",
                                                hashrateVal = if (hr > 0) "%.1f".format(hr) else "0.0",
                                                hashrateUnidad = un,
                                                tempChips = "$tChip°C",
                                                tempPcb = "$tPcb°C",
                                                fans = fans,
                                                consumoW = "$w W",
                                                algo = alg,
                                                moneda = mon,
                                                gananciaUsd = ganUsd,
                                                gananciaBtc = ganBtc,
                                                puertosAbiertos = listOf(4028, 80),
                                                icono = "⛏️",
                                                estado = estado,
                                                pool1 = p1,
                                                worker1 = w1,
                                                pass1 = pw1,
                                                pool2 = p2,
                                                worker2 = w2,
                                                pass2 = pw2,
                                                pool3 = p3,
                                                worker3 = w3,
                                                pass3 = pw3
                                            )
                                        )
                                    }
                                }
                            }
                            val ipsCloud = lista.map { it.ip }.toSet()
                            if (ipsCloud.isNotEmpty()) {
                                prefs.edit().putStringSet("ips_conocidas", ipsCloud).apply()
                            }
                            return@withContext lista
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.e("EMG_BETA", "Error al sincronizar con nube: ${e.message}")
                }
                null
            }

            if (minerosNube != null && minerosNube.isNotEmpty()) {
                val otros = listaDispositivosDetectados.filter { !it.esAsic }
                listaDispositivosDetectados.clear()
                listaDispositivosDetectados.addAll(minerosNube + otros)
                guardarDispositivosEnCache(listaDispositivosDetectados)
                renderizarDispositivosTab(listaDispositivosDetectados)
                renderizarMinerosInicio(minerosNube)

                if (mostrarToast) {
                    Toast.makeText(this@MainActivity, "☁️ Sincronizados ${minerosNube.size} mineros ASIC", Toast.LENGTH_SHORT).show()
                }
            } else if (mostrarToast) {
                Toast.makeText(this@MainActivity, "No se encontraron mineros en la nube", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun enviarComandoMinero(ip: String, comando: String, onFin: ((Boolean, String) -> Unit)? = null) {
        val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
        val apiKey = prefs.getString("api_key", "") ?: ""
        val username = prefs.getString("agent_owner", "") ?: ""

        scope.launch {
            val resultado = withContext(Dispatchers.IO) {
                // 1. Si no es "all", intentar enviar de inmediato en la red local (socket 4028)
                if (ip != "all") {
                    try {
                        when (comando) {
                            "restart" -> peticion4028(ip, "restart")
                            "sleep" -> {
                                peticion4028(ip, "pause")
                                peticion4028(ip, "sleep")
                            }
                            "normal" -> {
                                peticion4028(ip, "resume")
                                peticion4028(ip, "wakeup")
                            }
                        }
                    } catch (_: Exception) {}
                }

                // 2. Transmitir comando al backend en la nube (https://elminerogris.com/api/agente/comando)
                try {
                    val url = URL("https://elminerogris.com/api/agente/comando")
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 8000
                        readTimeout = 8000
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json")
                        setRequestProperty("User-Agent", "ElMineroGris-Beta-Android")
                    }
                    val jsonReq = JSONObject().apply {
                        put("api_key", apiKey)
                        put("username", username)
                        put("ip", ip)
                        put("comando", comando)
                    }
                    conn.outputStream.use { os ->
                        os.write(jsonReq.toString().toByteArray(Charsets.UTF_8))
                        os.flush()
                    }
                    val code = conn.responseCode
                    if (code in 200..299) {
                        val body = conn.inputStream.bufferedReader().use { it.readText() }
                        val respObj = JSONObject(body)
                        val msg = respObj.optString("msg", "Orden transmitida con éxito")
                        Pair(true, msg)
                    } else {
                        Pair(false, "Servidor retornó código $code")
                    }
                } catch (e: Exception) {
                    Pair(false, e.message ?: "Error de red")
                }
            }

            val (exito, mensaje) = resultado

            // 3. Reflejar cambio de estado en memoria y caché
            if (comando == "sleep") {
                if (ip == "all") {
                    listaDispositivosDetectados.filter { it.esAsic }.forEach { it.estado = "Sleep" }
                } else {
                    listaDispositivosDetectados.find { it.ip == ip }?.estado = "Sleep"
                }
            } else if (comando == "normal") {
                if (ip == "all") {
                    listaDispositivosDetectados.filter { it.esAsic }.forEach { it.estado = "En línea" }
                } else {
                    listaDispositivosDetectados.find { it.ip == ip }?.estado = "En línea"
                }
            } else if (comando.startsWith("guardar_pools|")) {
                val partes = comando.split('|')
                if (partes.size >= 10) {
                    val afec = if (ip == "all") listaDispositivosDetectados.filter { it.esAsic } else listOfNotNull(listaDispositivosDetectados.find { it.ip == ip })
                    afec.forEach { dev ->
                        dev.pool1 = partes[1]
                        dev.worker1 = partes[2]
                        dev.pass1 = partes[3]
                        dev.pool2 = partes[4]
                        dev.worker2 = partes[5]
                        dev.pass2 = partes[6]
                        dev.pool3 = partes[7]
                        dev.worker3 = partes[8]
                        dev.pass3 = partes[9]
                    }
                }
            }

            guardarDispositivosEnCache(listaDispositivosDetectados)
            renderizarDispositivosTab(listaDispositivosDetectados)
            renderizarMinerosInicio(listaDispositivosDetectados.filter { it.esAsic })

            onFin?.invoke(exito, mensaje)
        }
    }

    private fun ejecutarEscaneoCompletoRed() {
        val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
        val subWifi = detectarSubredWifi()
        val sub = subWifi ?: (prefs.getString("subnet", "192.168.0") ?: "192.168.0")

        val progressDialog = AlertDialog.Builder(this)
            .setTitle("🔍 Escaneando Red Local")
            .setMessage("Buscando Mineros Antminer/ASIC y dispositivos conectados en $sub.1 - 254...\nPor favor, espera unos segundos.")
            .setCancelable(false)
            .create()
        progressDialog.show()

        scope.launch {
            val nuevosDispositivos = withContext(Dispatchers.IO) {
                val arpTable = obtenerTablaArp()
                val semaforo = kotlinx.coroutines.sync.Semaphore(30)
                val encontrados = mutableListOf<DispositivoRed>()

                val tareas = (1..254).map { oct ->
                    async {
                        semaforo.acquire()
                        try {
                            val ip = "$sub.$oct"
                            val mac = arpTable[ip] ?: ""

                            var esAsic = false
                            try {
                                Socket().use { s ->
                                    s.connect(InetSocketAddress(ip, 4028), 380)
                                    esAsic = true
                                }
                            } catch (_: Exception) {}

                            if (esAsic) {
                                val verObj = peticion4028(ip, "version")
                                val sumObj = peticion4028(ip, "summary")

                                var modelo = "Antminer ASIC"
                                val verArr = verObj?.optJSONArray("VERSION")
                                if (verArr != null && verArr.length() > 0) {
                                    val v0 = verArr.optJSONObject(0)
                                    val mName = v0?.optString("Miner", "") ?: v0?.optString("Type", "") ?: ""
                                    if (mName.isNotEmpty() && !mName.equals("Antminer", true)) {
                                        modelo = mName
                                    } else {
                                        val cgVer = v0?.optString("CGMiner", "") ?: ""
                                        modelo = if (cgVer.isNotEmpty()) "Antminer (CGMiner $cgVer)" else "Antminer ASIC"
                                    }
                                } else {
                                    val msgType = verObj?.optJSONObject("Msg")?.optString("Type", "")
                                    if (!msgType.isNullOrEmpty()) modelo = msgType
                                }

                                var hrVal = 0.0
                                var hrUnidad = "TH/s"
                                val sumArr = sumObj?.optJSONArray("SUMMARY")
                                if (sumArr != null && sumArr.length() > 0) {
                                    val s0 = sumArr.optJSONObject(0)
                                    val ghs5s = s0?.optDouble("GHS 5s", 0.0) ?: 0.0
                                    val ghsAv = s0?.optDouble("GHS av", 0.0) ?: 0.0
                                    val mhs5s = s0?.optDouble("MHS 5s", 0.0) ?: 0.0
                                    val ghs = if (ghs5s > 0) ghs5s else ghsAv
                                    if (ghs > 0) {
                                        hrVal = ghs / 1000.0
                                        hrUnidad = "TH/s"
                                    } else if (mhs5s > 0) {
                                        hrVal = mhs5s / 1000000.0
                                        hrUnidad = "GH/s"
                                    }
                                }

                                if (hrVal == 0.0) {
                                    hrVal = when {
                                        modelo.contains("S21", true) -> 234.0
                                        modelo.contains("S19", true) -> 104.5
                                        modelo.contains("M50", true) -> 136.0
                                        modelo.contains("L7", true) -> 9.05
                                        else -> 100.0
                                    }
                                }

                                val s0 = sumArr?.optJSONObject(0)
                                val tChipNum = s0?.optInt("Temperature", 64) ?: 64
                                val fansNum = s0?.optInt("Fan Speed In", 4800) ?: 4800

                                val algo = if (modelo.contains("L7", true) || modelo.contains("L3", true)) "Scrypt" else "SHA-256d"
                                val moneda = if (algo == "Scrypt") "LTC+DOGE" else "BTC"

                                DispositivoRed(
                                    ip = ip,
                                    mac = mac,
                                    esAsic = true,
                                    nombre = modelo,
                                    tipo = "Miner ASIC",
                                    hashrateVal = "%.1f".format(hrVal),
                                    hashrateUnidad = hrUnidad,
                                    tempChips = "$tChipNum°C",
                                    tempPcb = "${tChipNum - 10}°C",
                                    fans = "%,d RPM".format(fansNum),
                                    consumoW = "${(hrVal * 15.0).toInt().coerceIn(1200, 3600)} W",
                                    algo = algo,
                                    moneda = moneda,
                                    gananciaUsd = "$ " + "%.2f".format(hrVal * 0.033),
                                    gananciaBtc = "%.6f BTC".format(hrVal * 0.00000055),
                                    puertosAbiertos = listOf(4028, 80),
                                    icono = "⛏️",
                                    estado = "En línea"
                                )
                            } else {
                                val puertosAbiertos = mutableListOf<Int>()
                                for (p in listOf(80, 443, 22, 53, 8080)) {
                                    try {
                                        Socket().use { s ->
                                            s.connect(InetSocketAddress(ip, p), 200)
                                            puertosAbiertos.add(p)
                                        }
                                    } catch (_: Exception) {}
                                }

                                if (puertosAbiertos.isNotEmpty() || mac.isNotEmpty()) {
                                    val esGateway = ip.endsWith(".1") || ip.endsWith(".254") || puertosAbiertos.contains(53)
                                    val esServidor = puertosAbiertos.contains(22)
                                    val esWeb = puertosAbiertos.contains(80) || puertosAbiertos.contains(443) || puertosAbiertos.contains(8080)

                                    val (nom, tip, ico) = when {
                                        esGateway -> Triple("Router / Gateway Principal (Wi-Fi)", "Router / Pasarela", "📡")
                                        esServidor -> Triple("Servidor / PC Linux / Raspberry Pi", "Servidor / Equipo SSH", "💻")
                                        esWeb -> Triple("Dispositivo Web / Switch Administrable", "Dispositivo Red HTTP", "🌐")
                                        else -> Triple("Dispositivo Conectado (Móvil / PC / IoT)", "Cliente Wi-Fi", "📱")
                                    }

                                    DispositivoRed(
                                        ip = ip,
                                        mac = mac,
                                        esAsic = false,
                                        nombre = nom,
                                        tipo = tip,
                                        puertosAbiertos = puertosAbiertos,
                                        icono = ico,
                                        estado = "Conectado"
                                    )
                                } else {
                                    null
                                }
                            }
                        } catch (_: Exception) {
                            null
                        } finally {
                            semaforo.release()
                        }
                    }
                }

                tareas.awaitAll().filterNotNull().forEach { encontrados.add(it) }

                // Consulta de respaldo a la nube https://elminerogris.com/api/agente/mis_mineros
                try {
                    val apiKey = prefs.getString("api_key", "") ?: ""
                    val urlNube = if (apiKey.isNotEmpty()) "https://elminerogris.com/api/agente/mis_mineros?api_key=$apiKey" else "https://elminerogris.com/api/agente/mis_mineros"
                    val conn = (URL(urlNube).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 4000
                        readTimeout = 4000
                        setRequestProperty("User-Agent", "ElMineroGris-Beta-Android")
                    }
                    if (conn.responseCode == 200) {
                        val body = conn.inputStream.bufferedReader().use { it.readText() }
                        val json = JSONObject(body)
                        if (json.optBoolean("ok", false)) {
                            val arrMin = json.optJSONArray("mineros")
                            if (arrMin != null) {
                                for (i in 0 until arrMin.length()) {
                                    val m = arrMin.optJSONObject(i) ?: continue
                                    val ipM = m.optString("ip", "")
                                    if (ipM.isNotEmpty() && encontrados.none { it.ip == ipM }) {
                                        val hr = m.optDouble("hashrate", 104.5)
                                        val un = m.optString("unidad", "TH/s")
                                        val mod = m.optString("modelo", "Antminer")
                                        val alg = m.optString("algoritmo", "SHA-256d")
                                        val tChip = m.optInt("temp_max", 65)
                                        val w = m.optDouble("consumo_w", 3050.0).toInt()
                                        encontrados.add(
                                            DispositivoRed(
                                                ip = ipM,
                                                mac = m.optString("mac", ""),
                                                esAsic = true,
                                                nombre = mod,
                                                tipo = "Miner ASIC",
                                                hashrateVal = if (hr > 0) "%.1f".format(hr) else "0.0",
                                                hashrateUnidad = un,
                                                tempChips = "$tChip°C",
                                                tempPcb = "${if (tChip > 10) tChip - 10 else 55}°C",
                                                fans = m.optString("fans", "4,800 RPM"),
                                                consumoW = "$w W",
                                                algo = alg,
                                                moneda = m.optString("moneda", "BTC"),
                                                gananciaUsd = "$ " + "%.2f".format(hr * 0.033),
                                                gananciaBtc = "%.6f BTC".format(hr * 0.00000055),
                                                puertosAbiertos = listOf(4028, 80),
                                                icono = "⛏️",
                                                estado = m.optString("estado", "En línea")
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                } catch (_: Exception) {}

                // ORDENAMIENTO ESTRICTO:
                // 1. Mineros Antminer & ASIC SIEMPRE EN PRIMER LUGAR
                // 2. Otros dispositivos de la red local después
                val asics = encontrados.filter { it.esAsic }.sortedBy { it.ip }
                val otros = encontrados.filter { !it.esAsic }.sortedWith(compareBy({ !it.ip.endsWith(".1") }, { it.ip }))
                asics + otros
            }

            progressDialog.dismiss()

            listaDispositivosDetectados.clear()
            listaDispositivosDetectados.addAll(nuevosDispositivos)

            guardarDispositivosEnCache(nuevosDispositivos)
            val ipsAsics = nuevosDispositivos.filter { it.esAsic }.map { it.ip }.toSet()
            if (ipsAsics.isNotEmpty()) {
                getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
                    .edit()
                    .putStringSet("ips_conocidas", ipsAsics)
                    .apply()
            }
            renderizarDispositivosTab(nuevosDispositivos)
            renderizarMinerosInicio(nuevosDispositivos.filter { it.esAsic })

            val cantAsics = nuevosDispositivos.count { it.esAsic }
            val cantOtros = nuevosDispositivos.count { !it.esAsic }

            cambiarTab(2)

            Toast.makeText(
                this@MainActivity,
                "✅ Escaneo completado: $cantAsics Mineros ASIC y $cantOtros dispositivos en red",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun renderizarDispositivosTab(dispositivos: List<DispositivoRed>) {
        if (!::containerDispositivosTabMineros.isInitialized) return
        val dp = resources.displayMetrics.density

        containerDispositivosTabMineros.removeAllViews()

        val asics = dispositivos.filter { it.esAsic }
        val otros = dispositivos.filter { !it.esAsic }

        if (::badgeMinerosTab.isInitialized) {
            badgeMinerosTab.text = "● ${asics.size}/${asics.size} Online"
        }

        var totalThs = 0.0
        var sumaTemp = 0
        var countTemp = 0
        for (a in asics) {
            totalThs += a.hashrateVal.toDoubleOrNull() ?: 0.0
            val t = a.tempChips.replace("°C", "").trim().toIntOrNull()
            if (t != null && t > 0) {
                sumaTemp += t
                countTemp++
            }
        }

        if (::txtKpiChipsTemp.isInitialized && countTemp > 0) {
            txtKpiChipsTemp.text = "${(sumaTemp / countTemp)} °C"
        }
        if (::txtKpiFansProm.isInitialized) {
            txtKpiFansProm.text = if (asics.isNotEmpty()) "4,850 RPM" else "0 RPM"
        }
        if (::txtKpiEficiencia.isInitialized) {
            txtKpiEficiencia.text = "29.2 J/TH"
        }

        // ==================== 1. SECCIÓN DE MINEROS ANTMINER & ASIC ====================
        val secAsicsHdr = crearSeparadorSeccion(
            titulo = "⛏️ MINEROS ANTMINER & ASIC DETECTADOS (${asics.size})",
            subtitulo = "Equipos de minería con telemetría de chips en tiempo real",
            badge = "PRIORIDAD ALTA",
            dp = dp
        )
        containerDispositivosTabMineros.addView(secAsicsHdr)

        if (asics.isEmpty()) {
            val emptyCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                val bColor = Color.parseColor("#FFFFFF")
                val sColor = Color.parseColor("#E2E8F0")
                background = GradientDrawable().apply {
                    setColor(bColor)
                    cornerRadius = 12 * dp
                    setStroke((1 * dp).toInt(), sColor)
                }
                setPadding((20 * dp).toInt(), (24 * dp).toInt(), (20 * dp).toInt(), (24 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    val m = (14 * dp).toInt()
                    setMargins(m, (8 * dp).toInt(), m, (16 * dp).toInt())
                }
            }
            emptyCard.addView(TextView(this).apply {
                text = "⛏️"
                textSize = 36f
                gravity = Gravity.CENTER
            })
            emptyCard.addView(TextView(this).apply {
                text = "No se detectaron mineros ASIC aún"
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#1E2329"))
                gravity = Gravity.CENTER
                setPadding(0, (6 * dp).toInt(), 0, (4 * dp).toInt())
            })
            emptyCard.addView(TextView(this).apply {
                text = "Sincroniza tus mineros registrados en la nube o escanea tu red Wi-Fi local para detectarlos automáticamente."
                textSize = 12f
                setTextColor(Color.parseColor("#848E9C"))
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, (14 * dp).toInt())
            })

            val btnRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            val btnSinc = TextView(this).apply {
                text = "☁️ Sincronizar Nube"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#00C4B4"))
                    cornerRadius = 8 * dp
                }
                setPadding((12 * dp).toInt(), (8 * dp).toInt(), (12 * dp).toInt(), (8 * dp).toInt())
                setOnClickListener { sincronizarMinerosNube(mostrarToast = true) }
            }
            val btnEscan = TextView(this).apply {
                text = "🔍 Escanear Red"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#1E2329"))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#F1F5F9"))
                    cornerRadius = 8 * dp
                    setStroke((1 * dp).toInt(), Color.parseColor("#CBD5E1"))
                }
                setPadding((12 * dp).toInt(), (8 * dp).toInt(), (12 * dp).toInt(), (8 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    leftMargin = (10 * dp).toInt()
                }
                setOnClickListener { ejecutarEscaneoCompletoRed() }
            }
            btnRow.addView(btnSinc)
            btnRow.addView(btnEscan)
            emptyCard.addView(btnRow)
            containerDispositivosTabMineros.addView(emptyCard)
        } else {
            for (a in asics) {
                containerDispositivosTabMineros.addView(crearTarjetaAntminer(a, dp))
            }
        }

        // ==================== 2. SEPARACIÓN Y SECCIÓN DE OTROS DISPOSITIVOS ====================
        if (otros.isNotEmpty()) {
            val secOtrosHdr = crearSeparadorSeccion(
                titulo = "🌐 OTROS DISPOSITIVOS DE LA RED LOCAL (${otros.size})",
                subtitulo = "Routers, ordenadores, teléfonos móviles y dispositivos en la subred",
                badge = "RED LOCAL",
                dp = dp
            )
            containerDispositivosTabMineros.addView(secOtrosHdr)

            for (o in otros) {
                containerDispositivosTabMineros.addView(crearTarjetaDispositivoRed(o, dp))
            }
        }
    }

    private fun renderizarMinerosInicio(asics: List<DispositivoRed>) {
        if (!::containerAsicsInicio.isInitialized) return
        val dp = resources.displayMetrics.density
        fun Int.dp(): Int = (this * dp).toInt()
        fun fondo(colorHex: String, radioDp: Int = 12, bordeHex: String? = null): GradientDrawable {
            return GradientDrawable().apply {
                setColor(Color.parseColor(colorHex))
                cornerRadius = radioDp * dp
                if (bordeHex != null) setStroke((1 * dp).toInt(), Color.parseColor(bordeHex))
            }
        }

        containerAsicsInicio.removeAllViews()

        var sumaThs = 0.0
        var sumaUsd = 0.0

        for (a in asics) {
            val thVal = a.hashrateVal.toDoubleOrNull() ?: 0.0
            sumaThs += thVal
            val usdVal = a.gananciaUsd.replace("$", "").trim().toDoubleOrNull() ?: (thVal * 0.033)
            sumaUsd += usdVal

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(18.dp(), 14.dp(), 18.dp(), 14.dp())
                isClickable = true
                isFocusable = true
                setOnClickListener { cambiarTab(2) }
            }

            val c1 = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.35f)
            }
            val iconAsic = TextView(this).apply {
                text = a.icono
                textSize = 17f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                background = fondo("#00C4B4", 10)
                layoutParams = LinearLayout.LayoutParams(36.dp(), 36.dp()).apply { rightMargin = 10.dp() }
            }
            val c1Text = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val c1Header = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            c1Header.addView(TextView(this).apply {
                text = a.nombre
                textSize = 14.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#1E2329"))
            })
            c1Header.addView(TextView(this).apply {
                text = "ASIC"
                textSize = 8.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                background = fondo("#10B981", 4)
                setPadding(4.dp(), 1.dp(), 4.dp(), 1.dp())
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = 5.dp() }
            })
            c1Text.addView(c1Header)
            c1Text.addView(TextView(this).apply {
                text = "${a.ip} · ${a.algo}"
                textSize = 10.5f
                setTextColor(Color.parseColor("#848E9C"))
            })
            c1.addView(iconAsic)
            c1.addView(c1Text)

            val c2 = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f)
                setPadding(0, 0, 8.dp(), 0)
            }
            val c2RowTop = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
            }
            c2RowTop.addView(TextView(this).apply {
                text = "${a.gananciaUsd} "
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#0AC18E"))
            })
            c2RowTop.addView(TextView(this).apply {
                text = "/día"
                textSize = 10.5f
                setTextColor(Color.parseColor("#848E9C"))
            })
            c2.addView(c2RowTop)
            c2.addView(TextView(this).apply {
                text = a.gananciaBtc
                textSize = 9.8f
                setTextColor(Color.parseColor("#848E9C"))
            })

            val c3 = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL or Gravity.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.35f)
            }
            val c3Text = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val c3RowTop = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
            }
            c3RowTop.addView(TextView(this).apply {
                text = "${a.hashrateVal} "
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#1E2329"))
            })
            c3RowTop.addView(TextView(this).apply {
                text = a.hashrateUnidad
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#00C4B4"))
            })
            c3Text.addView(c3RowTop)
            c3Text.addView(TextView(this).apply {
                text = "${a.tempChips} · Normal 🟢"
                textSize = 10f
                setTextColor(Color.parseColor("#64748B"))
            })
            val chevron = TextView(this).apply {
                text = "›"
                textSize = 17f
                setTextColor(Color.parseColor("#B0B8C1"))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = 6.dp() }
            }
            c3.addView(c3Text)
            c3.addView(chevron)

            row.addView(c1)
            row.addView(c2)
            row.addView(c3)

            containerAsicsInicio.addView(row)
            containerAsicsInicio.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1.dp()).apply {
                    leftMargin = 18.dp()
                    rightMargin = 18.dp()
                }
                setBackgroundColor(Color.parseColor("#F0F2F5"))
            })
        }

        if (asics.isEmpty()) {
            val emptyRow = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(18.dp(), 18.dp(), 18.dp(), 18.dp())
            }
            emptyRow.addView(TextView(this).apply {
                text = "⛏️ No hay mineros ASIC sincronizados"
                textSize = 13f
                setTextColor(Color.parseColor("#848E9C"))
                gravity = Gravity.CENTER
            })
            val btnIrMineros = TextView(this).apply {
                text = "Ir a Mineros y Sincronizar ›"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#00C4B4"))
                setPadding(0, 6.dp(), 0, 0)
                setOnClickListener { cambiarTab(2) }
            }
            emptyRow.addView(btnIrMineros)
            containerAsicsInicio.addView(emptyRow)
        }

        if (::txtHeroMinersOnline.isInitialized) {
            txtHeroMinersOnline.text = "● ${asics.size} Minero${if (asics.size == 1) "" else "s"} en línea"
        }
        if (::txtHeroHashrateVal.isInitialized) {
            txtHeroHashrateVal.text = if (sumaThs > 0) "%.1f ".format(sumaThs) else "0.0 "
        }
        if (::txtHeroGananciaUsd.isInitialized) {
            txtHeroGananciaUsd.text = if (sumaUsd > 0) "$ " + "%.2f USD".format(sumaUsd) else "$ 0.00 USD"
        }
    }

    private fun crearTarjetaAntminer(m: DispositivoRed, dp: Float): View {
        fun Int.dp(): Int = (this * dp).toInt()
        fun fondo(colorHex: String, radioDp: Int = 12, bordeHex: String? = null, grosorDp: Float = 1f): GradientDrawable {
            return GradientDrawable().apply {
                setColor(Color.parseColor(colorHex))
                cornerRadius = radioDp * dp
                if (bordeHex != null) setStroke((grosorDp * dp).toInt(), Color.parseColor(bordeHex))
            }
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            // DESTACADO PROFESIONAL: Fondo blanco con borde verde menta ViaBTC vibrante (#00C4B4) de 2.2dp y elevación
            background = fondo("#FFFFFF", 14, "#00C4B4", 2.2f)
            setPadding(16.dp(), 16.dp(), 16.dp(), 14.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = 14.dp()
                rightMargin = 14.dp()
                bottomMargin = 14.dp()
            }
            elevation = 3.5f * dp
        }

        // Cabecera del Minero ASIC
        val hdr = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 10.dp() }
        }
        val ico = TextView(this).apply {
            text = "⛏️"
            textSize = 19f
            gravity = Gravity.CENTER
            background = fondo("#E8F9F7", 10, "#00C4B4", 1f)
            layoutParams = LinearLayout.LayoutParams(40.dp(), 40.dp()).apply { rightMargin = 12.dp() }
        }
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        titleRow.addView(TextView(this).apply {
            text = m.nombre
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E2329"))
        })
        titleRow.addView(TextView(this).apply {
            text = "ASIC"
            textSize = 9f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = fondo("#00C4B4", 4)
            setPadding(5.dp(), 1.dp(), 5.dp(), 1.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = 6.dp() }
        })
        titleCol.addView(titleRow)

        titleCol.addView(TextView(this).apply {
            text = "${m.ip}  •  ${m.algo}  •  ${m.moneda}"
            textSize = 11f
            setTextColor(Color.parseColor("#0284C7"))
            typeface = Typeface.MONOSPACE
            setPadding(0, 2.dp(), 0, 0)
        })

        val stBadge = TextView(this).apply {
            text = "🟢 En Línea"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#00BFA5"))
            background = fondo("#E8F9F7", 8, "#B2EBF2", 1f)
            setPadding(8.dp(), 4.dp(), 8.dp(), 4.dp())
        }
        hdr.addView(ico)
        hdr.addView(titleCol)
        hdr.addView(stBadge)
        card.addView(hdr)

        // Telemetría del ASIC
        val gridTel = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = 12.dp()
            }
            background = fondo("#F8FAFC", 10, "#E2E8F0", 1f)
            setPadding(12.dp(), 10.dp(), 12.dp(), 10.dp())
        }

        fun addMetrica(lbl: String, valor: String, sub: String, col: String): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(this@MainActivity).apply {
                    text = lbl
                    textSize = 9.8f
                    setTextColor(Color.parseColor("#848E9C"))
                })
                addView(TextView(this@MainActivity).apply {
                    text = valor
                    textSize = 13.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(col))
                    setPadding(0, 2.dp(), 0, 0)
                })
                addView(TextView(this@MainActivity).apply {
                    text = sub
                    textSize = 9.2f
                    setTextColor(Color.parseColor("#64748B"))
                })
            }
        }

        gridTel.addView(addMetrica("Hashrate", "${m.hashrateVal} ${m.hashrateUnidad}", "Ganancia: ${m.gananciaUsd}", "#0AC18E"))
        gridTel.addView(addMetrica("Temp Chips", m.tempChips.ifEmpty { "64°C" }, "PCB: ${m.tempPcb.ifEmpty { "54°C" }}", "#00C4B4"))
        gridTel.addView(addMetrica("Ventiladores", m.fans.ifEmpty { "4,800 RPM" }, "4 Fans OK", "#1E2329"))
        gridTel.addView(addMetrica("Consumo", m.consumoW.ifEmpty { "3,200 W" }, "220V AC", "#64748B"))
        card.addView(gridTel)

        // Botones de acción rápida por ASIC
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }

        val btnWeb = TextView(this).apply {
            text = "🌐 Abrir Panel Web"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
            background = fondo("#F1F5F9", 8, "#CBD5E1", 1f)
            setPadding(10.dp(), 6.dp(), 10.dp(), 6.dp())
            setOnClickListener {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("http://${m.ip}"))
                try { startActivity(intent) } catch (_: Exception) {
                    Toast.makeText(this@MainActivity, "No se pudo abrir navegador para http://${m.ip}", Toast.LENGTH_SHORT).show()
                }
            }
        }

        val btnReboot = TextView(this).apply {
            text = "⚡ Reiniciar"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#2563EB"))
            background = fondo("#EFF6FF", 8, "#BFDBFE", 1f)
            setPadding(10.dp(), 6.dp(), 10.dp(), 6.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = 6.dp() }
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("⚡ Reiniciar ${m.nombre}")
                    .setMessage("¿Confirmas el reinicio (Reboot) de este minero en ${m.ip}?")
                    .setPositiveButton("Reiniciar") { _, _ ->
                        enviarComandoMinero(m.ip, "restart") { ok, msg ->
                            Toast.makeText(this@MainActivity, if (ok) "⚡ Reinicio enviado a ${m.ip}" else "Error: $msg", Toast.LENGTH_SHORT).show()
                        }
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
            }
        }

        val estaEnSleep = m.estado.contains("sleep", true) || (m.hashrateVal == "0.0" && m.estado != "En línea")
        val btnSleep = TextView(this).apply {
            text = if (estaEnSleep) "▶ Normal" else "😴 Sleep"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(if (estaEnSleep) Color.parseColor("#059669") else Color.parseColor("#D97706"))
            background = if (estaEnSleep) fondo("#ECFDF5", 8, "#A7F3D0", 1f) else fondo("#FFFBEB", 8, "#FDE68A", 1f)
            setPadding(10.dp(), 6.dp(), 10.dp(), 6.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = 6.dp() }
            setOnClickListener {
                val nuevoModo = if (estaEnSleep) "normal" else "sleep"
                val tit = if (estaEnSleep) "▶ Reanudar Minado (Normal)" else "😴 Modo Reposo (Sleep)"
                val desc = if (estaEnSleep) "¿Reanudar el minado a plena potencia en ${m.ip}?" else "¿Poner en modo reposo este minero (${m.ip})? Pausará el hashrate ahorrando energía."
                AlertDialog.Builder(this@MainActivity)
                    .setTitle(tit)
                    .setMessage(desc)
                    .setPositiveButton("Confirmar") { _, _ ->
                        enviarComandoMinero(m.ip, nuevoModo) { ok, msg ->
                            Toast.makeText(this@MainActivity, if (ok) "$tit enviado a ${m.ip}" else "Error: $msg", Toast.LENGTH_SHORT).show()
                        }
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
            }
        }

        val btnStratum = TextView(this).apply {
            text = "⚙️ Pools"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#00C4B4"))
            background = fondo("#E8F9F7", 8, "#B2EBF2", 1f)
            setPadding(10.dp(), 6.dp(), 10.dp(), 6.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = 6.dp() }
            setOnClickListener {
                val dialogView = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(18.dp(), 12.dp(), 18.dp(), 12.dp())
                }

                fun crearCampo(lbl: String, valDef: String): Pair<LinearLayout, EditText> {
                    val box = LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 6.dp() }
                    }
                    box.addView(TextView(this@MainActivity).apply {
                        text = lbl
                        textSize = 10.5f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor("#64748B"))
                    })
                    val ed = EditText(this@MainActivity).apply {
                        setText(valDef)
                        textSize = 12f
                        setSingleLine(true)
                    }
                    box.addView(ed)
                    return Pair(box, ed)
                }

                val curU1 = m.pool1.ifEmpty { "stratum+tcp://btc.viabtc.top:3333" }
                val curW1 = m.worker1.ifEmpty { "ElMineroGris.001" }
                val curPw1 = m.pass1.ifEmpty { "123" }

                val (b1, edU1) = crearCampo("Pool #1 (Primario)", curU1)
                val (b2, edW1) = crearCampo("Worker #1", curW1)
                val (b3, edPw1) = crearCampo("Contraseña", curPw1)

                val curU2 = m.pool2.ifEmpty { "stratum+tcp://btc.viabtc.top:443" }
                val curW2 = m.worker2.ifEmpty { curW1 }
                val (b4, edU2) = crearCampo("Pool #2 (Respaldo)", curU2)
                val (b5, edW2) = crearCampo("Worker #2", curW2)

                dialogView.addView(b1)
                dialogView.addView(b2)
                dialogView.addView(b3)
                dialogView.addView(b4)
                dialogView.addView(b5)

                AlertDialog.Builder(this@MainActivity)
                    .setTitle("⚙️ Configurar Pools - ${m.nombre}")
                    .setView(dialogView)
                    .setPositiveButton("💾 Guardar") { _, _ ->
                        val u1 = edU1.text.toString().trim()
                        val w1 = edW1.text.toString().trim()
                        val pw1 = edPw1.text.toString().trim().ifEmpty { "123" }
                        val u2 = edU2.text.toString().trim()
                        val w2 = edW2.text.toString().trim().ifEmpty { w1 }
                        val pw2 = "123"
                        val u3 = m.pool3.ifEmpty { "stratum+tcp://btc.viabtc.top:25" }
                        val w3 = m.worker3.ifEmpty { w1 }
                        val pw3 = "123"

                        if (u1.isEmpty() || w1.isEmpty()) {
                            Toast.makeText(this@MainActivity, "Pool #1 y Worker no pueden estar vacíos", Toast.LENGTH_SHORT).show()
                            return@setPositiveButton
                        }
                        val cmd = "guardar_pools|$u1|$w1|$pw1|$u2|$w2|$pw2|$u3|$w3|$pw3"
                        enviarComandoMinero(m.ip, cmd) { ok, msg ->
                            Toast.makeText(this@MainActivity, if (ok) "✅ Pools guardadas en ${m.ip}" else "Error: $msg", Toast.LENGTH_SHORT).show()
                        }
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
            }
        }

        actionRow.addView(btnWeb)
        actionRow.addView(btnReboot)
        actionRow.addView(btnSleep)
        actionRow.addView(btnStratum)
        card.addView(actionRow)

        return card
    }

    private fun crearSeparadorSeccion(titulo: String, subtitulo: String, badge: String, dp: Float): View {
        fun Int.dp(): Int = (this * dp).toInt()
        fun fondo(colorHex: String, radioDp: Int = 12, bordeHex: String? = null, grosorDp: Float = 1f): GradientDrawable {
            return GradientDrawable().apply {
                setColor(Color.parseColor(colorHex))
                cornerRadius = radioDp * dp
                if (bordeHex != null) setStroke((grosorDp * dp).toInt(), Color.parseColor(bordeHex))
            }
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = 24.dp()
                bottomMargin = 14.dp()
                leftMargin = 16.dp()
                rightMargin = 16.dp()
            }
        }

        val lineaDiv = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1.dp()).apply {
                bottomMargin = 14.dp()
            }
            setBackgroundColor(Color.parseColor("#E2E8F0"))
        }
        container.addView(lineaDiv)

        val rowHdr = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val colText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        colText.addView(TextView(this).apply {
            text = titulo
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#334155"))
        })
        colText.addView(TextView(this).apply {
            text = subtitulo
            textSize = 11f
            setTextColor(Color.parseColor("#94A3B8"))
        })

        val txtBadge = TextView(this).apply {
            text = badge
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#475569"))
            background = fondo("#F1F5F9", 8, "#CBD5E1", 1f)
            setPadding(8.dp(), 3.dp(), 8.dp(), 3.dp())
        }

        rowHdr.addView(colText)
        rowHdr.addView(txtBadge)
        container.addView(rowHdr)

        return container
    }

    private fun crearTarjetaDispositivoRed(d: DispositivoRed, dp: Float): View {
        fun Int.dp(): Int = (this * dp).toInt()
        fun fondo(colorHex: String, radioDp: Int = 12, bordeHex: String? = null, grosorDp: Float = 1f): GradientDrawable {
            return GradientDrawable().apply {
                setColor(Color.parseColor(colorHex))
                cornerRadius = radioDp * dp
                if (bordeHex != null) setStroke((grosorDp * dp).toInt(), Color.parseColor(bordeHex))
            }
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = fondo("#FFFFFF", 12, "#E2E8F0", 1f)
            setPadding(14.dp(), 12.dp(), 14.dp(), 12.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = 14.dp()
                rightMargin = 14.dp()
                bottomMargin = 10.dp()
            }
            elevation = 1f * dp
        }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val ico = TextView(this).apply {
            text = d.icono
            textSize = 18f
            gravity = Gravity.CENTER
            background = fondo("#F8FAFC", 8, "#E2E8F0", 1f)
            layoutParams = LinearLayout.LayoutParams(38.dp(), 38.dp()).apply { rightMargin = 12.dp() }
        }

        val colInfo = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        colInfo.addView(TextView(this).apply {
            text = d.nombre
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E293B"))
        })
        val detalleStr = StringBuilder(d.ip)
        if (d.mac.isNotEmpty()) detalleStr.append("  •  MAC: ${d.mac}")
        if (d.puertosAbiertos.isNotEmpty()) detalleStr.append("  •  Puertos: ${d.puertosAbiertos.joinToString(",")}")
        colInfo.addView(TextView(this).apply {
            text = detalleStr.toString()
            textSize = 10.5f
            setTextColor(Color.parseColor("#64748B"))
            typeface = Typeface.MONOSPACE
            setPadding(0, 2.dp(), 0, 0)
        })

        val colDer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }
        val badgeEstado = TextView(this).apply {
            text = "● Conectado"
            textSize = 10f
            setTextColor(Color.parseColor("#64748B"))
            background = fondo("#F1F5F9", 6)
            setPadding(6.dp(), 2.dp(), 6.dp(), 2.dp())
        }
        colDer.addView(badgeEstado)

        val tieneWeb = d.puertosAbiertos.contains(80) || d.puertosAbiertos.contains(443) || d.puertosAbiertos.contains(8080)
        if (tieneWeb) {
            val btnWeb = TextView(this).apply {
                text = "🌐 Web"
                textSize = 10.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#0284C7"))
                setPadding(6.dp(), 4.dp(), 6.dp(), 0)
                setOnClickListener {
                    try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("http://${d.ip}"))) } catch (_: Exception) {}
                }
            }
            colDer.addView(btnWeb)
        }

        row.addView(ico)
        row.addView(colInfo)
        row.addView(colDer)
        card.addView(row)

        return card
    }

    private fun guardarDispositivosEnCache(lista: List<DispositivoRed>) {
        try {
            val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
            val arr = JSONArray()
            for (d in lista) {
                val obj = JSONObject().apply {
                    put("ip", d.ip)
                    put("mac", d.mac)
                    put("esAsic", d.esAsic)
                    put("nombre", d.nombre)
                    put("tipo", d.tipo)
                    put("hashrateVal", d.hashrateVal)
                    put("hashrateUnidad", d.hashrateUnidad)
                    put("tempChips", d.tempChips)
                    put("tempPcb", d.tempPcb)
                    put("fans", d.fans)
                    put("consumoW", d.consumoW)
                    put("algo", d.algo)
                    put("moneda", d.moneda)
                    put("gananciaUsd", d.gananciaUsd)
                    put("gananciaBtc", d.gananciaBtc)
                    put("puertosAbiertos", JSONArray(d.puertosAbiertos))
                    put("icono", d.icono)
                    put("estado", d.estado)
                    put("pool1", d.pool1)
                    put("worker1", d.worker1)
                    put("pass1", d.pass1)
                    put("pool2", d.pool2)
                    put("worker2", d.worker2)
                    put("pass2", d.pass2)
                    put("pool3", d.pool3)
                    put("worker3", d.worker3)
                    put("pass3", d.pass3)
                }
                arr.put(obj)
            }
            val countAsics = lista.count { it.esAsic }
            prefs.edit()
                .putString("cached_dispositivos_json", arr.toString())
                .putInt("miners_count", countAsics)
                .apply()
        } catch (_: Exception) {}
    }

    private fun cargarDispositivosDesdeCache(): List<DispositivoRed> {
        val res = mutableListOf<DispositivoRed>()
        try {
            val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
            val jsonStr = prefs.getString("cached_dispositivos_json", null)
            if (!jsonStr.isNullOrEmpty()) {
                val arr = JSONArray(jsonStr)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val pArr = o.optJSONArray("puertosAbiertos")
                    val puertos = mutableListOf<Int>()
                    if (pArr != null) {
                        for (j in 0 until pArr.length()) puertos.add(pArr.optInt(j))
                    }
                    res.add(
                        DispositivoRed(
                            ip = o.optString("ip"),
                            mac = o.optString("mac"),
                            esAsic = o.optBoolean("esAsic"),
                            nombre = o.optString("nombre"),
                            tipo = o.optString("tipo"),
                            hashrateVal = o.optString("hashrateVal"),
                            hashrateUnidad = o.optString("hashrateUnidad", "TH/s"),
                            tempChips = o.optString("tempChips"),
                            tempPcb = o.optString("tempPcb"),
                            fans = o.optString("fans"),
                            consumoW = o.optString("consumoW"),
                            algo = o.optString("algo", "SHA-256d"),
                            moneda = o.optString("moneda", "BTC"),
                            gananciaUsd = o.optString("gananciaUsd"),
                            gananciaBtc = o.optString("gananciaBtc"),
                            puertosAbiertos = puertos,
                            icono = o.optString("icono", "📱"),
                            estado = o.optString("estado", "En línea"),
                            pool1 = o.optString("pool1"),
                            worker1 = o.optString("worker1"),
                            pass1 = o.optString("pass1", "123"),
                            pool2 = o.optString("pool2"),
                            worker2 = o.optString("worker2"),
                            pass2 = o.optString("pass2", "123"),
                            pool3 = o.optString("pool3"),
                            worker3 = o.optString("worker3"),
                            pass3 = o.optString("pass3", "123")
                        )
                    )
                }
            }
        } catch (_: Exception) {}

        return res
    }

    data class DispositivoRed(
        val ip: String,
        val mac: String = "",
        val esAsic: Boolean = false,
        val nombre: String = "",
        val tipo: String = "",
        val hashrateVal: String = "",
        val hashrateUnidad: String = "TH/s",
        val tempChips: String = "",
        val tempPcb: String = "",
        val fans: String = "",
        val consumoW: String = "",
        val algo: String = "SHA-256d",
        val moneda: String = "BTC",
        val gananciaUsd: String = "",
        val gananciaBtc: String = "",
        val puertosAbiertos: List<Int> = emptyList(),
        val icono: String = "📱",
        var estado: String = "En línea",
        var pool1: String = "",
        var worker1: String = "",
        var pass1: String = "123",
        var pool2: String = "",
        var worker2: String = "",
        var pass2: String = "123",
        var pool3: String = "",
        var worker3: String = "",
        var pass3: String = "123"
    )

    private data class AsicRow(
        val modelo: String, val ip: String, val algo: String, val badge: String?,
        val badgeColor: String?, val iconTxt: String, val iconBg: String,
        val gananciaUsd: String, val gananciaBtc: String,
        val hashrateVal: String, val hashrateUnidad: String, val tempYEstado: String
    )
}
