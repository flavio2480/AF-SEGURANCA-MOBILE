package br.com.afseguranca.mobile

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 24)
            setBackgroundColor(Color.rgb(12, 18, 28))
        }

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

        val count = TextView(this).apply {
            text = "0 / 25 câmeras cadastradas"
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(0, 12, 0, 16)
        }
        root.addView(count)

        val add = Button(this).apply {
            text = "ADICIONAR CÂMERA"
            setOnClickListener {
                Toast.makeText(this@MainActivity, "Cadastro de câmera será habilitado na próxima etapa.", Toast.LENGTH_LONG).show()
            }
        }
        root.addView(add, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        val methods = TextView(this).apply {
            text = "\nMétodos previstos de cadastro\n\n• Ler QR Code\n• Buscar dispositivos na rede local\n• Inserir dados manualmente\n\nCompatibilidade de transmissão depende do suporte RTSP/ONVIF ou da API oficial de cada fabricante."
            textSize = 15f
            setTextColor(Color.WHITE)
        }
        root.addView(methods)

        val status = TextView(this).apply {
            text = "\nProjeto inicial • versão 0.1.0"
            textSize = 12f
            setTextColor(Color.LTGRAY)
        }
        root.addView(status)

        setContentView(root)
    }
}
