package com.zilsayac.app

import android.os.Bundle
import android.view.LayoutInflater
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var containerPeriods: LinearLayout
    private lateinit var tvLiveStatus: TextView
    private val rowViews = mutableListOf<android.view.View>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        containerPeriods = findViewById(R.id.container_periods)
        tvLiveStatus = findViewById(R.id.tv_live_status)

        findViewById<Button>(R.id.btn_add_period).setOnClickListener {
            addRow(Period("${rowViews.size + 1}. Ders", "08:28", "08:30", "09:10"))
        }

        findViewById<Button>(R.id.btn_load_default).setOnClickListener {
            renderPeriods(ScheduleStorage.defaultPeriods())
        }

        findViewById<Button>(R.id.btn_save).setOnClickListener {
            val saved = collectPeriods()
            ScheduleStorage.savePeriods(this, saved)
            ZilWidgetProvider.updateAllWidgets(this)
            refreshStatusBanner()
            Toast.makeText(this, "Kaydedildi ve Widget güncellendi!", Toast.LENGTH_SHORT).show()
        }

        renderPeriods(ScheduleStorage.loadPeriods(this))
        refreshStatusBanner()
    }

    private fun renderPeriods(periods: List<Period>) {
        containerPeriods.removeAllViews()
        rowViews.clear()
        for (p in periods) {
            addRow(p)
        }
    }

    private fun addRow(period: Period) {
        val view = LayoutInflater.from(this).inflate(R.layout.item_period, containerPeriods, false)
        view.findViewById<EditText>(R.id.et_name).setText(period.name)
        view.findViewById<EditText>(R.id.et_teacher_bell).setText(period.teacherBell)
        view.findViewById<EditText>(R.id.et_start).setText(period.startTime)
        view.findViewById<EditText>(R.id.et_end).setText(period.endTime)

        view.findViewById<Button>(R.id.btn_delete).setOnClickListener {
            containerPeriods.removeView(view)
            rowViews.remove(view)
        }

        containerPeriods.addView(view)
        rowViews.add(view)
    }

    private fun collectPeriods(): List<Period> {
        val result = mutableListOf<Period>()
        for (view in rowViews) {
            val name = view.findViewById<EditText>(R.id.et_name).text.toString().trim().ifEmpty { "Ders" }
            val teacher = view.findViewById<EditText>(R.id.et_teacher_bell).text.toString().trim()
            val start = view.findViewById<EditText>(R.id.et_start).text.toString().trim()
            val end = view.findViewById<EditText>(R.id.et_end).text.toString().trim()
            if (ScheduleStorage.toMinutes(start) != null && ScheduleStorage.toMinutes(end) != null) {
                result.add(Period(name, teacher, start, end))
            }
        }
        return result.sortedBy { ScheduleStorage.toMinutes(it.startTime) ?: Int.MAX_VALUE }
    }

    private fun refreshStatusBanner() {
        val status = ScheduleStorage.evaluateNow(this)
        val bgRes = when (status.state) {
            BellState.CLASS -> R.drawable.widget_bg_red
            BellState.RECESS -> R.drawable.widget_bg_green
            BellState.TEACHER -> R.drawable.widget_bg_yellow
            BellState.OUTSIDE -> R.drawable.widget_bg_gray
        }
        tvLiveStatus.setBackgroundResource(bgRes)
        tvLiveStatus.setTextColor(
            if (status.state == BellState.TEACHER) android.graphics.Color.parseColor("#212121")
            else android.graphics.Color.WHITE
        )
        val minText = if (status.minutesLeft > 0) " (${status.minutesLeft} dk)" else ""
        tvLiveStatus.text = "${status.title} — ${status.subtitle}$minText"
    }
}
