package br.com.afseguranca.mobile

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildHome()
        refreshCameras()
    }

    private fun buildHome() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 24)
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
            setPadding(0, 8, 0, 24)
        }
        root.addView(subtitle)

        count = TextView(this).apply {
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(0, 12, 0, 16)
        }
        root.addView(count)

        addButton("ADICIONAR MANUALMENTE") { showManualForm() }
        addButton("LER QR CODE") {
            Toast.makeText(this, "Leitor QR Code será integrado na próxima versão.", Toast.LENGTH_LONG).show()
        }
        addButton("BUSCAR NA REDE WI-FI") {
            Toast.makeText(this, "A descoberta de dispositivos será integrada na próxima versão.", Toast.LENGTH_LONG).show()
        }

        val section = TextView(this).apply {
            text = "\nCÂMERAS CADASTRADAS"
            textSize = 14f
            setTextColor(Color.LTGRAY)
        }
        root.addView(section)
        cameraList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(cameraList)

        val note = TextView(this).apply {
            text = "\nVersão 0.2.0 • Cadastro local em desenvolvimento. A visualização ao vivo ainda não está disponível. A compatibilidade depende de RTSP/ONVIF ou API oficial do fabricante."
            textSize = 12f
            setTextColor(Color.LTGRAY)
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
                Toast.makeText(this, "Dados básicos da câmera salvos neste celular.", Toast.LENGTH_LONG).show()
            }
            .show()
    }

    private fun loadCameras(): JSONArray {
        return try { JSONArray(prefs.getString("items", "[]")) } catch (_: Exception) { JSONArray() }
    }

    private fun refreshCameras() {
        val items = loadCameras()
        count.text = "${items.length()} / 25 câmeras cadastradas"
        cameraList.removeAllViews()
        if (items.length() == 0) {
            val empty = TextView(this).apply {
                text = "Nenhuma câmera cadastrada ainda."
                setTextColor(Color.LTGRAY)
                setPadding(0, 8, 0, 8)
            }
            cameraList.addView(empty)
        }
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val line = TextView(this).apply {
                text = "${i + 1}. ${item.optString("name")}\n   ${item.optString("host")}:${item.optInt("port")}"
                textSize = 14f
                setTextColor(Color.WHITE)
                setPadding(12, 12, 12, 12)
                setBackgroundColor(Color.rgb(28, 39, 54))
            }
            val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            params.setMargins(0, 6, 0, 6)
            cameraList.addView(line, params)
        }
    }
}
