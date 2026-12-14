package br.com.afseguranca.mobile

import androidx.activity.ComponentActivity
import android.app.AlertDialog
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

class MainActivity : ComponentActivity() {
    private val prefs by lazy { getSharedPreferences("af_cameras", MODE_PRIVATE) }
    private lateinit var root: LinearLayout
    private lateinit var count: TextView
    private lateinit var cameraList: LinearLayout
    private lateinit var gridInfo: TextView
    private var gridSize = 4

    private val qrLauncher = registerForActivityResult(ScanContract()) { result ->
        if (result.contents != null) showCameraForm(parseQr(result.contents))
        else Toast.makeText(this, "Leitura cancelada.", Toast.LENGTH_SHORT).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildHome()
        refreshCameras()
    }

    private fun buildHome() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 24, 20, 24)
            setBackgroundColor(Color.rgb(12, 18, 28))
        }
        val scroll = ScrollView(this)
        scroll.addView(root)
        val title = TextView(this).apply {
            text = "AF SEGURANÇA"
            textSize = 25f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        root.addView(title, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        val subtitle = TextView(this).apply {
            text = "MOBILE • CENTRAL DE MONITORAMENTO"
            textSize = 12f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 18)
        }
        root.addView(subtitle)
        count = TextView(this).apply {
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(0, 8, 0, 12)
        }
        root.addView(count)
        val panelTitle = TextView(this).apply {
            text = "PAINEL DE VISUALIZAÇÃO"
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding(0, 10, 0, 8)
        }
        root.addView(panelTitle)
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
        addButton("BUSCAR NA REDE WI-FI") {
            Toast.makeText(this, "Busca de câmeras na rede ainda será implementada.", Toast.LENGTH_LONG).show()
        }
        root.addView(TextView(this).apply {
            text = "\nCADASTRO LOCAL • O QR Code pode preencher os dados se contiver informações compatíveis. A leitura não garante acesso à câmera; vídeo ao vivo e busca na rede ainda não estão implementados."
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 12, 0, 8)
        })
        setContentView(scroll)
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
            if (!info.isNullOrBlank()) camera.put("user", info.substringBefore(":"))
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
        fun field(hint: String, key: String, defaultValue: String = ""): EditText =
            EditText(this).apply {
                this.hint = hint
                setSingleLine(true)
                setText(prefill.optString(key).ifBlank { defaultValue })
                form.addView(this, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
        val name = field("Nome da câmera (ex.: Entrada)", "name", "Câmera " + (current.length() + 1))
        val host = field("IP ou endereço", "host")
        val port = field("Porta (padrão RTSP: 554)", "port", "554")
        val user = field("Usuário da câmera", "user")
        val stream = field("Caminho RTSP (opcional)", "stream")
        AlertDialog.Builder(this)
            .setTitle(if (prefill.has("host")) "Conferir dados do QR Code" else "Cadastro manual • " + (current.length() + 1) + "/25")
            .setMessage("Confira os dados antes de salvar. A leitura do QR não valida a conexão.")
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
                val camera = JSONObject().apply {
                    put("name", cameraName)
                    put("host", address)
                    put("port", portValue.toInt())
                    put("user", user.text.toString().trim())
                    put("stream", stream.text.toString().trim())
                }
                current.put(camera)
                prefs.edit().putString("items", current.toString()).apply()
                refreshCameras()
                Toast.makeText(this, "Cadastro salvo neste celular. Vídeo ainda não conectado.", Toast.LENGTH_LONG).show()
            }
            .show()
    }

    private fun loadCameras(): JSONArray =
        try { JSONArray(prefs.getString("items", "[]")) } catch (_: Exception) { JSONArray() }

    private fun refreshCameras() {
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
                    setPadding(4, 12, 4, 12)
                    setBackgroundColor(Color.rgb(28, 39, 54))
                }
                tile.addView(TextView(this).apply {
                    text = if (camera != null) camera.optString("name", "Câmera " + (index + 1)) else "CÂMERA " + (index + 1)
                    textSize = if (gridSize >= 16) 10f else 12f
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                })
                tile.addView(TextView(this).apply {
                    text = if (camera != null) "CADASTRADA\nSEM VÍDEO" else "SEM SINAL\nDEMONSTRAÇÃO"
                    textSize = if (gridSize >= 16) 8f else 10f
                    setTextColor(Color.LTGRAY)
                    gravity = Gravity.CENTER
                    setPadding(0, 8, 0, 0)
                })
                val params = LinearLayout.LayoutParams(0, if (gridSize == 1) 230 else 104, 1f)
                params.setMargins(3, 3, 3, 3)
                row.addView(tile, params)
                index++
            }
            cameraList.addView(row, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }
}
