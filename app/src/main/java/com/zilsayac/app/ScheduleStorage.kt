package com.zilsayac.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

data class Period(
    val name: String,
    val teacherBell: String,
    val startTime: String,
    val endTime: String
)

enum class BellState {
    CLASS,      // Kırmızı
    RECESS,     // Yeşil
    TEACHER,    // Sarı
    OUTSIDE     // Koyu Lacivert/Gri
}

data class CurrentStatus(
    val state: BellState,
    val title: String,
    val subtitle: String,
    val remainingMillis: Long,
    val nextTransitionEpochMillis: Long // Bir sonraki zil/durum geçişinin tam zamanı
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

    private fun epochForMinutesToday(minutesOfDay: Int, addDays: Int = 0): Long {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, addDays)
        cal.set(Calendar.HOUR_OF_DAY, minutesOfDay / 60)
        cal.set(Calendar.MINUTE, minutesOfDay % 60)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun evaluateNow(context: Context): CurrentStatus {
        val periods = loadPeriods(context)
        if (periods.isEmpty()) {
            return CurrentStatus(BellState.OUTSIDE, "PROGRAM YOK", "Ders saati ekleyin", 0L, 0L)
        }

        val nowMs = System.currentTimeMillis()

        for (i in periods.indices) {
            val p = periods[i]
            val startMin = toMinutes(p.startTime) ?: continue
            val endMin = toMinutes(p.endTime) ?: continue
            val teacherMin = toMinutes(p.teacherBell) ?: (startMin - 2).coerceAtLeast(0)

            val startMs = epochForMinutesToday(startMin)
            val endMs = epochForMinutesToday(endMin)
            val teacherMs = epochForMinutesToday(teacherMin)

            // 1. Ders saati içinde (Kırmızı)
            if (nowMs in startMs until endMs) {
                val left = (endMs - nowMs).coerceAtLeast(0L)
                val sub = if (i == periods.lastIndex) "Çıkış ziline kalan" else "Teneffüse kalan"
                return CurrentStatus(BellState.CLASS, p.name.uppercase(), sub, left, endMs)
            }

            // 2. Öğretmen zili ile ders başlangıcı arası (Sarı)
            if (teacherMs < startMs && nowMs in teacherMs until startMs) {
                val left = (startMs - nowMs).coerceAtLeast(0L)
                return CurrentStatus(BellState.TEACHER, "ÖĞRETMEN ZİLİ", "${p.name} başlamasına", left, startMs)
            }

            // 3. Teneffüs (Yeşil)
            if (i < periods.lastIndex) {
                val nextP = periods[i + 1]
                val nextStartMin = toMinutes(nextP.startTime) ?: continue
                val nextTeacherMin = toMinutes(nextP.teacherBell) ?: (nextStartMin - 2).coerceAtLeast(endMin)
                val nextTeacherMs = epochForMinutesToday(nextTeacherMin)

                if (nowMs in endMs until nextTeacherMs) {
                    val left = (nextTeacherMs - nowMs).coerceAtLeast(0L)
                    return CurrentStatus(BellState.RECESS, "TENEFFÜS", "Öğretmen ziline kalan", left, nextTeacherMs)
                }
            }
        }

        // Okul öncesi
        val first = periods.first()
        val firstStartMin = toMinutes(first.startTime) ?: 0
        val firstTeacherMin = toMinutes(first.teacherBell) ?: firstStartMin
        val firstTeacherMsToday = epochForMinutesToday(firstTeacherMin)

        if (nowMs < firstTeacherMsToday) {
            val left = (firstTeacherMsToday - nowMs).coerceAtLeast(0L)
            return CurrentStatus(BellState.OUTSIDE, "OKUL ÖNCESİ", "İlk öğretmen ziline", left, firstTeacherMsToday)
        }

        // Okul dışı (yarının ilk öğretmen ziline alarm kur)
        val firstTeacherMsTomorrow = epochForMinutesToday(firstTeacherMin, addDays = 1)
        return CurrentStatus(BellState.OUTSIDE, "OKUL DIŞI", "Bugünkü dersler tamamlandı", 0L, firstTeacherMsTomorrow)
    }
}
