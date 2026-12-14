package br.com.afseguranca.mobile

import android.app.Activity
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
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("af_cameras", MODE_PRIVATE) }
    private lateinit var root: LinearLayout
    private lateinit var count: TextView
    private lateinit var cameraList: LinearLayout
    private lateinit var gridInfo: TextView
    private var gridSize = 4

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
            val button = Button(this).apply {
                text = size.toString()
                textSize = 12f
                minWidth = 58
                setOnClickListener {
                    gridSize = size
                    refreshCameras()
                }
            }
            selectorRow.addView(button)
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

        addButton("ADICIONAR MANUALMENTE") { showManualForm() }
        addButton("LER QR CODE") {
            Toast.makeText(this, "Leitor QR Code ainda será implementado.", Toast.LENGTH_LONG).show()
        }
        addButton("BUSCAR NA REDE WI-FI") {
            Toast.makeText(this, "Busca de câmeras na rede ainda será implementada.", Toast.LENGTH_LONG).show()
        }

        val note = TextView(this).apply {
            text = "\nMODO DE DEMONSTRAÇÃO • As posições são ilustrativas. Nenhum vídeo está sendo recebido. Cadastro local disponível; QR Code, busca na rede e transmissão ao vivo ainda não estão implementados."
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 12, 0, 8)
        }
        root.addView(note)
        setContentView(scroll)
    }

    private fun addButton(label: String, action: () -> Unit) {
        val button = Button(this).apply {
            text = label
            setOnClickListener { action() }
        }
        root.addView(button, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun showManualForm() {
        val current = loadCameras()
        if (current.length() >= 25) {
            Toast.makeText(this, "Limite de 25 câmeras atingido.", Toast.LENGTH_LONG).show()
            return
        }

        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 8, 28, 0)
        }
        fun field(hint: String, value: String = ""): EditText {
            return EditText(this).apply {
                this.hint = hint
                setSingleLine(true)
                setText(value)
                form.addView(this, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
        }
        val name = field("Nome da câmera (ex.: Entrada)")
        val host = field("IP ou endereço (ex.: 192.168.1.100)")
        val port = field("Porta (padrão RTSP: 554)", "554")
        val user = field("Usuário da câmera")
        val stream = field("Caminho RTSP (opcional)")

        AlertDialog.Builder(this)
            .setTitle("Cadastro manual • ${current.length() + 1}/25")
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

    private fun loadCameras(): JSONArray {
        return try { JSONArray(prefs.getString("items", "[]")) } catch (_: Exception) { JSONArray() }
    }

    private fun refreshCameras() {
        val items = loadCameras()
        count.text = "${items.length()} / 25 câmeras cadastradas"
        gridInfo.text = "Exibindo ${gridSize} posição(ões) • selecione 1, 4, 9, 16 ou 25"
        cameraList.removeAllViews()

        val columns = when (gridSize) {
            1 -> 1
            4 -> 2
            9 -> 3
            16 -> 4
            else -> 5
        }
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
                val tileTitle = TextView(this).apply {
                    text = if (camera != null) camera.optString("name", "Câmera ${index + 1}") else "CÂMERA ${index + 1}"
                    textSize = if (gridSize >= 16) 10f else 12f
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                }
                val status = TextView(this).apply {
                    text = if (camera != null) "CADASTRADA\nSEM VÍDEO" else "SEM SINAL\nDEMONSTRAÇÃO"
                    textSize = if (gridSize >= 16) 8f else 10f
                    setTextColor(Color.LTGRAY)
                    gravity = Gravity.CENTER
                    setPadding(0, 8, 0, 0)
                }
                tile.addView(tileTitle)
                tile.addView(status)
                val params = LinearLayout.LayoutParams(0, if (gridSize == 1) 230 else 104, 1f)
                params.setMargins(3, 3, 3, 3)
                row.addView(tile, params)
                index++
            }
            cameraList.addView(row, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }
}
