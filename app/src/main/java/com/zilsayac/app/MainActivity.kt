package com.zilsayac.app

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton

class MainActivity : AppCompatActivity() {

    private lateinit var containerPeriods: LinearLayout
    private lateinit var bannerLiveStatus: LinearLayout
    private lateinit var tvLiveTitle: TextView
    private lateinit var tvLiveSubtitle: TextView
    private lateinit var tvLiveMinutes: TextView
    private lateinit var tvLiveUnit: TextView
    private val rowViews = mutableListOf<View>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        containerPeriods = findViewById(R.id.container_periods)
        bannerLiveStatus = findViewById(R.id.banner_live_status)
        tvLiveTitle = findViewById(R.id.tv_live_title)
        tvLiveSubtitle = findViewById(R.id.tv_live_subtitle)
        tvLiveMinutes = findViewById(R.id.tv_live_minutes)
        tvLiveUnit = findViewById(R.id.tv_live_unit)

        findViewById<MaterialButton>(R.id.btn_add_period).setOnClickListener {
            addRow(Period("${rowViews.size + 1}. Ders", "08:28", "08:30", "09:10"))
        }

        findViewById<MaterialButton>(R.id.btn_load_default).setOnClickListener {
            renderPeriods(ScheduleStorage.defaultPeriods())
        }

        findViewById<MaterialButton>(R.id.btn_save).setOnClickListener {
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

        view.findViewById<TextView>(R.id.btn_delete).setOnClickListener {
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
        val (bgRes, textColor, subColor) = when (status.state) {
            BellState.CLASS -> Triple(R.drawable.widget_bg_red, Color.WHITE, Color.parseColor("#FEE2E2"))
            BellState.RECESS -> Triple(R.drawable.widget_bg_green, Color.WHITE, Color.parseColor("#DCFCE7"))
            BellState.TEACHER -> Triple(R.drawable.widget_bg_yellow, Color.parseColor("#0F172A"), Color.parseColor("#334155"))
            BellState.OUTSIDE -> Triple(R.drawable.widget_bg_gray, Color.WHITE, Color.parseColor("#CBD5E1"))
        }
        bannerLiveStatus.setBackgroundResource(bgRes)
        tvLiveTitle.text = status.title
        tvLiveSubtitle.text = status.subtitle
        tvLiveMinutes.text = if (status.minutesLeft > 0) "${status.minutesLeft}" else "--"

        tvLiveTitle.setTextColor(textColor)
        tvLiveSubtitle.setTextColor(subColor)
        tvLiveMinutes.setTextColor(textColor)
        tvLiveUnit.setTextColor(subColor)
    }
}
