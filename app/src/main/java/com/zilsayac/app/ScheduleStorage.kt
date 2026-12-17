package com.zilsayac.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

data class Period(
    val name: String,
    val teacherBell: String, // HH:mm (tenefüs ile ders başlangıcı arası sarı alan)
    val startTime: String,   // HH:mm (ders başlangıcı)
    val endTime: String      // HH:mm (ders bitişi / teneffüs başlangıcı)
)

enum class BellState {
    CLASS,      // Kırmızı
    RECESS,     // Yeşil
    TEACHER,    // Sarı (teneffüs sonrası öğretmen zili ile ders başlangıcı arası)
    OUTSIDE     // Gri
}

data class CurrentStatus(
    val state: BellState,
    val title: String,
    val subtitle: String,
    val minutesLeft: Int
)

object ScheduleStorage {
    private const val PREF_NAME = "zilsayac_prefs"
    private const val KEY_PERIODS = "periods_json"

    fun savePeriods(context: Context, periods: List<Period>) {
        val arr = JSONArray()
        for (p in periods) {
            val obj = JSONObject().apply {
                put("name", p.name)
                put("teacherBell", p.teacherBell)
                put("startTime", p.startTime)
                put("endTime", p.endTime)
            }
            arr.put(obj)
        }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PERIODS, arr.toString())
            .apply()
    }

    fun loadPeriods(context: Context): List<Period> {
        val json = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PERIODS, null) ?: return defaultPeriods()
        return try {
            val arr = JSONArray(json)
            val list = mutableListOf<Period>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    Period(
                        name = obj.optString("name", "${i + 1}. Ders"),
                        teacherBell = obj.optString("teacherBell", "08:28"),
                        startTime = obj.optString("startTime", "08:30"),
                        endTime = obj.optString("endTime", "09:10")
                    )
                )
            }
            list.sortedBy { toMinutes(it.startTime) ?: Int.MAX_VALUE }
        } catch (e: Exception) {
            defaultPeriods()
        }
    }

    fun defaultPeriods(): List<Period> = listOf(
        Period("1. Ders", "08:28", "08:30", "09:10"),
        Period("2. Ders", "09:20", "09:22", "10:02"),
        Period("3. Ders", "10:12", "10:14", "10:54"),
        Period("4. Ders", "11:04", "11:06", "11:46"),
        Period("5. Ders", "11:56", "11:58", "12:38"),
        Period("6. Ders", "13:18", "13:20", "14:00"),
        Period("7. Ders", "14:10", "14:12", "14:52")
    )

    fun toMinutes(hhmm: String): Int? {
        val parts = hhmm.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    fun evaluateNow(context: Context): CurrentStatus {
        val periods = loadPeriods(context)
        if (periods.isEmpty()) {
            return CurrentStatus(BellState.OUTSIDE, "PROGRAM YOK", "Ders saati ekleyin", 0)
        }

        val cal = Calendar.getInstance()
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

        for (i in periods.indices) {
            val p = periods[i]
            val start = toMinutes(p.startTime) ?: continue
            val end = toMinutes(p.endTime) ?: continue
            val teacher = toMinutes(p.teacherBell) ?: (start - 2).coerceAtLeast(0)

            // 1. Ders saati içinde (Kırmızı)
            if (nowMin in start until end) {
                val left = end - nowMin
                val sub = if (i == periods.lastIndex) "Çıkış ziline kalan" else "Teneffüse kalan"
                return CurrentStatus(BellState.CLASS, p.name.uppercase(), sub, left)
            }

            // 2. Öğretmen zili ile ders başlangıcı arası (Sarı)
            if (teacher < start && nowMin in teacher until start) {
                val left = start - nowMin
                return CurrentStatus(BellState.TEACHER, "ÖĞRETMEN ZİLİ", "${p.name} başlamasına", left)
            }

            // 3. İki ders arası teneffüs (Yeşil)
            if (i < periods.lastIndex) {
                val nextP = periods[i + 1]
                val nextStart = toMinutes(nextP.startTime) ?: continue
                val nextTeacher = toMinutes(nextP.teacherBell) ?: (nextStart - 2).coerceAtLeast(end)
                if (nowMin in end until nextTeacher) {
                    val left = nextTeacher - nowMin
                    return CurrentStatus(BellState.RECESS, "TENEFFÜS", "Öğretmen ziline kalan", left)
                }
            }
        }

        val first = periods.first()
        val firstStart = toMinutes(first.startTime) ?: 0
        val firstTeacher = toMinutes(first.teacherBell) ?: firstStart
        if (nowMin < firstTeacher) {
            return CurrentStatus(BellState.OUTSIDE, "OKUL ÖNCESİ", "İlk öğretmen ziline", firstTeacher - nowMin)
        }
        return CurrentStatus(BellState.OUTSIDE, "OKUL DIŞI", "Dersler tamamlandı", 0)
    }
}
