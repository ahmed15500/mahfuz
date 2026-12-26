package com.ahmed.mahfuz

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import java.io.File

// شاشة تشخيص عادية تمامًا: Activity نظام وTextView بس، بلا ComponentActivity
// ولا Compose ولا مكتبات، فما تقعش بنفس سبب الوقعة اللي بتعرضها.
class DiagActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val text = intent.getStringExtra("trace") ?: ""
        val tv = android.widget.TextView(this).apply {
            this.text = text; textSize = 15f; setPadding(48, 64, 48, 32)
            setTextColor(android.graphics.Color.rgb(23, 45, 58))
        }
        val btn = android.widget.Button(this).apply {
            this.text = "متابعة للبرنامج"; textSize = 17f
            setOnClickListener {
                try { File(filesDir, "last-crash.txt").delete() } catch (_: Exception) {}
                startActivity(Intent(this@DiagActivity, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                finish()
            }
        }
        val root = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setBackgroundColor(android.graphics.Color.rgb(233, 239, 242))
            addView(android.widget.ScrollView(this@DiagActivity).apply { addView(tv) },
                android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(btn, android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    setMargins(48, 16, 48, 48) })
        }
        setContentView(root)
    }
}
