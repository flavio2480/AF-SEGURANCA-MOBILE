package br.com.afseguranca.mobile

import androidx.activity.ComponentActivity
import android.app.AlertDialog
import android.os.Bundle
import android.graphics.Color
import android.graphics.Bitmap
import android.net.Uri
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.ui.PlayerView
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.UUID

class MainActivity : ComponentActivity() {
    private val prefs by lazy { getSharedPreferences("af_cameras", MODE_PRIVATE) }
    private val securePrefs by lazy {
        val masterKey = MasterKey.Builder(this).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            this, "af_camera_secrets", masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }
    private lateinit var root: LinearLayout
    private lateinit var count: TextView
    private lateinit var cameraList: LinearLayout
    private lateinit var gridInfo: TextView
    private var gridSize = 4
    private val players = mutableListOf<ExoPlayer>()

    private val qrLauncher = registerForActivityResult(ScanContract()) { result ->
        if (result.contents != null) showCameraForm(parseQr(result.contents))
        else Toast.makeText(this, "Leitura cancelada.", Toast.LENGTH_SHORT).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildHome()
        refreshCameras()
    }

    override fun onDestroy() {
        releasePlayers()
        super.onDestroy()
    }

    private fun releasePlayers() {
        players.forEach { it.release() }
        players.clear()
    }

    private fun buildHome() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 24, 20, 24)
            setBackgroundColor(Color.rgb(12, 18, 28))
        }
        val scroll = ScrollView(this)
        scroll.addView(root)
        root.addView(TextView(this).apply {
            text = "AF SEGURANÇA"
            textSize = 25f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        root.addView(TextView(this).apply {
            text = "MOBILE • CENTRAL DE MONITORAMENTO"
            textSize = 12f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 18)
        })
        count = TextView(this).apply {
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(0, 8, 0, 12)
        }
        root.addView(count)
        root.addView(TextView(this).apply {
            text = "PAINEL DE VISUALIZAÇÃO AO VIVO"
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding(0, 10, 0, 8)
        })
        val selector = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val selectorRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        selector.addView(selectorRow)
        listOf(1, 4, 9, 16, 25).forEach { size ->
            selectorRow.addView(Button(this).apply {
                text = size.toString()
                textSize = 12f
                minWidth = 58
                setOnClickListener { gridSize = size; refreshCameras() }
            })
        }
        root.addView(selector)
        gridInfo = TextView(this).apply {
            textSize = 11f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 8)
        }
        root.addView(gridInfo)
        cameraList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(cameraList)
        addButton("ADICIONAR MANUALMENTE") { showCameraForm(JSONObject()) }
        addButton("LER QR CODE") { launchQrScanner() }
        addButton("GERAR QR PARA CONFIGURAR CÂMERA") { showProvisionQrForm() }
        addButton("BUSCAR NA REDE WI-FI (ONVIF)") { discoverOnvifCameras() }
        root.addView(TextView(this).apply {
            text = "\nRTSP AO VIVO • Informe endereço, porta, usuário, senha e caminho RTSP. A câmera precisa permitir acesso RTSP pela rede do celular. Câmeras Mibo ou serviços proprietários podem exigir integração oficial."
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 12, 0, 8)
        })
        setContentView(scroll)
    }

    private fun showProvisionQrForm() {
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 8, 28, 0)
        }
        fun input(hint: String, secret: Boolean = false): EditText =
            EditText(this).apply {
                this.hint = hint
                setSingleLine(true)
                if (secret) inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                form.addView(this, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
        val ssid = input("Nome exato da rede Wi-Fi (2,4 GHz)")
        val password = input("Senha do Wi-Fi", true)
        val cameraId = input("Identificador da câmera (campo i do QR de referência)")
        AlertDialog.Builder(this)
            .setTitle("QR de configuração CareCam")
            .setMessage("Preencha os dados da rede 2,4 GHz e o identificador da câmera. O formato segue os campos observados no QR de referência: n, p, i, f e c.")
            .setView(form)
            .setNegativeButton("CANCELAR", null)
            .setPositiveButton("GERAR QR") { _, _ ->
                val network = ssid.text.toString()
                val secret = password.text.toString()
                val deviceId = cameraId.text.toString()
                if (network.isBlank() || secret.isBlank() || deviceId.isBlank()) {
                    Toast.makeText(this, "Preencha rede, senha e identificador da câmera.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                if (listOf(network, secret, deviceId).any { it.contains("&") || it.contains("=") }) {
                    Toast.makeText(this, "Remova os caracteres & e = dos campos para evitar erro no QR.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val payload = "n=" + network + "&p=" + secret + "&i=" + deviceId + "&f=32&c=BR"
                try {
                    val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 900, 900)
                    val bitmap = Bitmap.createBitmap(900, 900, Bitmap.Config.RGB_565)
                    for (x in 0 until 900) for (y in 0 until 900) {
                        bitmap.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
                    }
                    val image = ImageView(this).apply {
                        setImageBitmap(bitmap)
                        adjustViewBounds = true
                        setPadding(12, 12, 12, 12)
                    }
                    val content = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        addView(image, ViewGroup.LayoutParams.MATCH_PARENT, 920)
                        addView(TextView(this@MainActivity).apply {
                            text = "Aproxime a tela da lente a 10–20 cm. Aguarde o aviso sonoro da câmera."
                            textSize = 14f
                            gravity = Gravity.CENTER
                            setPadding(12, 8, 12, 12)
                        })
                    }
                    AlertDialog.Builder(this)
                        .setTitle("QR pronto para leitura")
                        .setView(content)
                        .setPositiveButton("FECHAR", null)
                        .show()
                } catch (e: Exception) {
                    Toast.makeText(this, "Não foi possível gerar o QR Code: " + (e.message ?: "erro"), Toast.LENGTH_LONG).show()
                }
            }
            .show()
    }

    private fun discoverOnvifCameras() {
        if (loadCameras().length() >= 25) {
            Toast.makeText(this, "Limite de 25 câmeras atingido.", Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(this, "Procurando dispositivos ONVIF na rede local...", Toast.LENGTH_LONG).show()
        OnvifDiscovery.discover(this) { devices, error ->
            if (devices.isEmpty()) {
                val message = error ?: "Nenhum dispositivo ONVIF encontrado. Confirme se celular e câmera estão no mesmo Wi-Fi e se ONVIF está ativado."
                AlertDialog.Builder(this).setTitle("Busca ONVIF").setMessage(message).setPositiveButton("OK", null).show()
                return@discover
            }
            val labels = devices.map { it.name + " • " + it.host }.toTypedArray()
            AlertDialog.Builder(this).setTitle("Dispositivos encontrados: " + devices.size)
                .setItems(labels) { _, which ->
                    val device = devices[which]
                    val prefill = JSONObject().apply {
                        put("name", device.name); put("host", device.host); put("port", 554)
                        put("user", ""); put("stream", "")
                    }
                    AlertDialog.Builder(this).setTitle("Dispositivo localizado")
                        .setMessage("IP: " + device.host + "\nEndereço ONVIF: " + device.xaddr + "\n\nA busca localizou o equipamento. Para abrir o vídeo, ainda precisamos de usuário, senha e caminho RTSP.")
                        .setNegativeButton("FECHAR", null)
                        .setPositiveButton("CADASTRAR") { _, _ -> showCameraForm(prefill) }.show()
                }.setNegativeButton("FECHAR", null).show()
        }
    }

    private fun launchQrScanner() {
        if (loadCameras().length() >= 25) {
            Toast.makeText(this, "Limite de 25 câmeras atingido.", Toast.LENGTH_LONG).show()
            return
        }
        val options = ScanOptions().apply {
            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            setPrompt("Aponte para o QR Code da câmera")
            setBeepEnabled(true)
            setOrientationLocked(false)
        }
        qrLauncher.launch(options)
    }

    private fun parseQr(raw: String): JSONObject {
        val camera = JSONObject().apply {
            put("name", "Câmera " + (loadCameras().length() + 1))
            put("port", 554)
            put("user", "")
            put("stream", "")
        }
        try {
            val value = raw.trim()
            if (value.startsWith("{")) {
                val data = JSONObject(value)
                camera.put("name", data.optString("name", data.optString("camera", camera.optString("name"))))
                camera.put("host", data.optString("host", data.optString("ip", data.optString("address", ""))))
                camera.put("port", data.optInt("port", 554))
                camera.put("user", data.optString("user", data.optString("username", "")))
                camera.put("stream", data.optString("stream", data.optString("path", data.optString("rtsp", ""))))
                val url = data.optString("url", "")
                if (url.startsWith("rtsp://")) applyRtspUrl(camera, url)
            } else if (value.startsWith("rtsp://")) applyRtspUrl(camera, value)
            else camera.put("host", value)
        } catch (_: Exception) {
            camera.put("host", raw.trim())
        }
        return camera
    }

    private fun applyRtspUrl(camera: JSONObject, url: String) {
        try {
            val uri = URI(url)
            camera.put("host", uri.host ?: "")
            camera.put("port", if (uri.port > 0) uri.port else 554)
            camera.put("stream", uri.rawPath ?: "")
            val info = uri.rawUserInfo
            if (!info.isNullOrBlank()) {
                camera.put("user", info.substringBefore(":"))
                camera.put("qrPassword", info.substringAfter(":", ""))
            }
        } catch (_: Exception) {
            camera.put("stream", url)
        }
    }

    private fun addButton(label: String, action: () -> Unit) {
        root.addView(Button(this).apply {
            text = label
            setOnClickListener { action() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun showCameraForm(prefill: JSONObject) {
        val current = loadCameras()
        if (current.length() >= 25) {
            Toast.makeText(this, "Limite de 25 câmeras atingido.", Toast.LENGTH_LONG).show()
            return
        }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 8, 28, 0)
        }
        fun field(hint: String, key: String, defaultValue: String = "", secret: Boolean = false): EditText =
            EditText(this).apply {
                this.hint = hint
                setSingleLine(true)
                if (secret) inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                setText(prefill.optString(key).ifBlank { defaultValue })
                form.addView(this, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
        val name = field("Nome da câmera (ex.: Entrada)", "name", "Câmera " + (current.length() + 1))
        val host = field("IP ou endereço da câmera", "host")
        val port = field("Porta (padrão RTSP: 554)", "port", "554")
        val user = field("Usuário da câmera", "user")
        val password = field("Senha da câmera", "qrPassword", secret = true)
        val stream = field("Caminho RTSP (ex.: /cam/realmonitor?channel=1&subtype=0)", "stream")
        AlertDialog.Builder(this)
            .setTitle(if (prefill.has("host")) "Conferir dados do QR Code" else "Cadastro manual • " + (current.length() + 1) + "/25")
            .setMessage("A senha será guardada nas preferências criptografadas deste celular.")
            .setView(form)
            .setNegativeButton("CANCELAR", null)
            .setPositiveButton("SALVAR") { _, _ ->
                val cameraName = name.text.toString().trim()
                val address = host.text.toString().trim()
                val portValue = port.text.toString().trim()
                if (cameraName.isBlank() || address.isBlank() || portValue.toIntOrNull() == null) {
                    Toast.makeText(this, "Informe nome, endereço e uma porta válida.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val id = UUID.randomUUID().toString()
                val camera = JSONObject().apply {
                    put("id", id)
                    put("name", cameraName)
                    put("host", address)
                    put("port", portValue.toInt())
                    put("user", user.text.toString().trim())
                    put("stream", stream.text.toString().trim())
                }
                securePrefs.edit().putString(id, password.text.toString()).apply()
                current.put(camera)
                prefs.edit().putString("items", current.toString()).apply()
                refreshCameras()
                Toast.makeText(this, "Câmera cadastrada. Tentando abrir o RTSP.", Toast.LENGTH_LONG).show()
            }
            .show()
    }

    private fun loadCameras(): JSONArray =
        try { JSONArray(prefs.getString("items", "[]")) } catch (_: Exception) { JSONArray() }

    private fun makeRtspUrl(camera: JSONObject): String {
        val host = camera.optString("host").trim()
        val stream = camera.optString("stream").trim()
        if (host.startsWith("rtsp://")) return host
        val port = camera.optInt("port", 554)
        val user = camera.optString("user").trim()
        val id = camera.optString("id")
        val password = if (id.isNotBlank()) securePrefs.getString(id, "") ?: "" else ""
        val auth = if (user.isNotBlank()) Uri.encode(user) + ":" + Uri.encode(password) + "@" else ""
        val path = if (stream.isBlank()) "" else if (stream.startsWith("/")) stream else "/" + stream
        return "rtsp://" + auth + host + ":" + port + path
    }

    private fun refreshCameras() {
        releasePlayers()
        val items = loadCameras()
        count.text = items.length().toString() + " / 25 câmeras cadastradas"
        gridInfo.text = "Exibindo " + gridSize + " posição(ões) • selecione 1, 4, 9, 16 ou 25"
        cameraList.removeAllViews()
        val columns = when (gridSize) { 1 -> 1; 4 -> 2; 9 -> 3; 16 -> 4; else -> 5 }
        val rows = (gridSize + columns - 1) / columns
        var index = 0
        for (rowIndex in 0 until rows) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            for (columnIndex in 0 until columns) {
                if (index >= gridSize) break
                val camera = items.optJSONObject(index)
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(3, 5, 3, 5)
                    setBackgroundColor(Color.rgb(28, 39, 54))
                }
                val label = if (camera != null) camera.optString("name", "Câmera " + (index + 1)) else "CÂMERA " + (index + 1)
                tile.addView(TextView(this).apply {
                    text = label
                    textSize = if (gridSize >= 16) 9f else 12f
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                })
                if (camera != null) {
                    val playerView = PlayerView(this).apply {
                        useController = true
                        resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                    tile.addView(playerView, ViewGroup.LayoutParams.MATCH_PARENT, if (gridSize == 1) 250 else if (gridSize >= 16) 90 else 150)
                    val player = ExoPlayer.Builder(this).build()
                    players.add(player)
                    playerView.player = player
                    player.addListener(object : Player.Listener {
                        override fun onPlayerError(error: PlaybackException) {
                            Toast.makeText(this@MainActivity, label + ": falha no RTSP. Confira endereço, credenciais e acesso à rede.", Toast.LENGTH_LONG).show()
                        }
                    })
                    val url = makeRtspUrl(camera)
                    try {
                        val item = MediaItem.fromUri(url)
                        val source = RtspMediaSource.Factory().setForceUseRtpTcp(true).createMediaSource(item)
                        player.setMediaSource(source)
                        player.prepare()
                        player.playWhenReady = true
                    } catch (_: Exception) {
                        tile.addView(TextView(this).apply {
                            text = "URL RTSP inválida"
                            setTextColor(Color.RED)
                        })
                    }
                } else {
                    tile.addView(TextView(this).apply {
                        text = "AGUARDANDO CADASTRO"
                        textSize = 9f
                        setTextColor(Color.LTGRAY)
                        gravity = Gravity.CENTER
                        setPadding(0, 16, 0, 16)
                    })
                }
                val params = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                params.setMargins(2, 2, 2, 2)
                row.addView(tile, params)
                index++
            }
            cameraList.addView(row, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }
}
