package com.example.twocolumns

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity() {
    private data class NoteRow(var left: String = "", var right: String = "", var green: Boolean = false, var order: Long = 0L)
    private val rows = mutableListOf<NoteRow>()
    private var nextOrder = 0L
    private lateinit var rowsContainer: LinearLayout
    private val prefs by lazy { getSharedPreferences("notes", MODE_PRIVATE) }
    private val red = Color.rgb(255, 205, 205)
    private val green = Color.rgb(190, 235, 199)
    private val empty = Color.rgb(250, 250, 250)
    private val line = Color.rgb(150, 150, 150)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
        }
        val header = TextView(this).apply {
            text = "ДВЕ КОЛОНКИ"
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(12, 18, 12, 18)
            setTextColor(Color.BLACK)
        }
        root.addView(header, LinearLayout.LayoutParams(-1, -2))
        val scroll = ScrollView(this).apply { isFillViewport = true }
        rowsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(8, 4, 8, 8)
        }
        scroll.addView(rowsContainer)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val addButton = Button(this).apply {
            text = "+ Добавить строку"
            textSize = 17f
            setOnClickListener {
                val item = NoteRow(order = nextOrder++)
                rows.add(item)
                renderRows()
                editRow(item, isNew = true)
            }
        }
        root.addView(addButton, LinearLayout.LayoutParams(-1, -2).apply { setMargins(12, 6, 12, 12) })
        setContentView(root)
        loadRows()
        renderRows()
    }

    private fun renderRows() {
        sortRows()
        rowsContainer.removeAllViews()
        rows.forEach { item ->
            val rowView = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(if (item.left.isBlank() && item.right.isBlank()) empty else if (item.green) green else red)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    if (item.left.isNotBlank() || item.right.isNotBlank()) {
                        item.green = !item.green
                        saveRows()
                        renderRows()
                    } else editRow(item)
                }
                setOnLongClickListener { editRow(item); true }
            }
            val leftText = makeCell(item.left)
            val divider = View(this).apply { setBackgroundColor(line) }
            val rightText = makeCell(item.right)
            rowView.addView(leftText, LinearLayout.LayoutParams(0, -2, 1f))
            rowView.addView(divider, LinearLayout.LayoutParams(dp(2), -1))
            rowView.addView(rightText, LinearLayout.LayoutParams(0, -2, 1f))
            rowView.minimumHeight = dp(76)
            rowsContainer.addView(rowView, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 0, 0, dp(2)) })
        }
    }

    private fun makeCell(value: String): TextView = TextView(this).apply {
        text = if (value.isBlank()) " " else value
        textSize = 18f
        setTextColor(Color.BLACK)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), dp(18), dp(12), dp(18))
        minHeight = dp(76)
    }

    private fun editRow(item: NoteRow, isNew: Boolean = false) {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val leftInput = EditText(this).apply {
            hint = "Левая ячейка"; textSize = 18f; setText(item.left); minLines = 2; gravity = Gravity.TOP
        }
        val rightInput = EditText(this).apply {
            hint = "Правая ячейка"; textSize = 18f; setText(item.right); minLines = 2; gravity = Gravity.TOP
        }
        content.addView(leftInput, LinearLayout.LayoutParams(-1, -2))
        content.addView(rightInput, LinearLayout.LayoutParams(-1, -2))
        val dialog = AlertDialog.Builder(this)
            .setTitle("Редактирование строки")
            .setView(content)
            .setPositiveButton("Сохранить") { _, _ ->
                item.left = leftInput.text.toString()
                item.right = rightInput.text.toString()
                if (item.left.isNotBlank() || item.right.isNotBlank()) {
                    if (isNew) item.green = false
                } else rows.remove(item)
                saveRows()
                renderRows()
            }
            .setNegativeButton("Отмена") { _, _ ->
                if (isNew) { rows.remove(item); renderRows() }
            }
            .create()
        dialog.setOnCancelListener { if (isNew) { rows.remove(item); renderRows() } }
        dialog.show()
    }

    private fun sortRows() {
        // Красные — сверху в порядке первоначального добавления.
        // Зелёные — ниже по числу из левой ячейки; при равенстве сохраняем порядок добавления.
        // Пустые строки остаются в самом низу.
        fun numberOf(item: NoteRow): Long? =
            Regex("\\d+").find(item.left)?.value?.toLongOrNull()

        rows.sortWith(
            compareBy<NoteRow> { item ->
                when {
                    item.left.isBlank() && item.right.isBlank() -> 2
                    item.green -> 1
                    else -> 0
                }
            }.thenBy { item ->
                when {
                    item.left.isBlank() && item.right.isBlank() -> Long.MAX_VALUE
                    item.green -> numberOf(item) ?: Long.MAX_VALUE
                    else -> item.order
                }
            }.thenBy { it.order }
        )
    }

    private fun saveRows() {
        sortRows()
        val array = JSONArray()
        rows.forEach { item ->
            array.put(JSONObject().apply {
                put("left", item.left); put("right", item.right); put("green", item.green); put("order", item.order)
            })
        }
        prefs.edit().putString("rows", array.toString()).apply()
    }

    private fun loadRows() {
        rows.clear()
        val saved = prefs.getString("rows", null) ?: return
        try {
            val array = JSONArray(saved)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val order = obj.optLong("order", i.toLong())
                rows.add(NoteRow(obj.optString("left"), obj.optString("right"), obj.optBoolean("green", false), order))
            }
            nextOrder = (rows.maxOfOrNull { it.order } ?: -1L) + 1L
        } catch (_: Exception) { rows.clear() }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
