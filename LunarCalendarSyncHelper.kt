package com.liquidglass.vncalendar.data

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Ghi sự kiện Âm lịch cả ngày (ví dụ: "ÂL 26/10 • Bính Ngọ") vào Lịch hệ thống (CalendarContract)
 * trong 60 ngày tới để ô "Không có sự kiện" dưới đồng hồ màn hình khóa ColorOS 17 tự hiển thị ngày Âm lịch.
 */
object LunarCalendarSyncHelper {

    private const val SYNC_TAG = "[LichKinhVN]"

    fun hasReadWritePermission(context: Context): Boolean {
        val readOk = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
        val writeOk = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED
        return readOk && writeOk
    }

    fun syncLunarDaysToSystemCalendar(context: Context, daysCount: Int = 60): Int {
        if (!hasReadWritePermission(context)) return -1
        val calendarId = findPrimaryWritableCalendarId(context) ?: return -2

        // Xóa sự kiện cũ do Lịch Kính tạo để tránh trùng lặp
        runCatching {
            context.contentResolver.delete(
                CalendarContract.Events.CONTENT_URI,
                "${CalendarContract.Events.DESCRIPTION} = ?",
                arrayOf(SYNC_TAG)
            )
        }

        val today = LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"))
        var inserted = 0
        for (offset in 0 until daysCount) {
            val d = today.plusDays(offset.toLong())
            val lunar = VietnameseLunarCalendar.convertSolarToLunar(d.dayOfMonth, d.monthValue, d.year)
            val title = buildString {
                append("ÂL ${lunar.compactDate} (${lunar.yearCanChi})")
                lunar.specialLabel?.let { append(" • $it") }
            }

            // Sự kiện ALL_DAY trong Android CalendarContract sử dụng UTC midnight
            val startUtc = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            val endUtc = d.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

            val values = ContentValues().apply {
                put(CalendarContract.Events.CALENDAR_ID, calendarId)
                put(CalendarContract.Events.TITLE, title)
                put(CalendarContract.Events.DESCRIPTION, SYNC_TAG)
                put(CalendarContract.Events.DTSTART, startUtc)
                put(CalendarContract.Events.DTEND, endUtc)
                put(CalendarContract.Events.ALL_DAY, 1)
                put(CalendarContract.Events.EVENT_TIMEZONE, "UTC")
                put(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_FREE)
            }
            val uri = runCatching {
                context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
            }.getOrNull()
            if (uri != null) inserted++
        }
        return inserted
    }

    private fun findPrimaryWritableCalendarId(context: Context): Long? {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.IS_PRIMARY,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL
        )
        val selection = "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?"
        val args = arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString())

        var fallbackId: Long? = null
        runCatching {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                selection,
                args,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
                val primaryIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.IS_PRIMARY)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIdx)
                    if (fallbackId == null) fallbackId = id
                    if (cursor.getInt(primaryIdx) == 1) {
                        return id
                    }
                }
            }
        }
        return fallbackId
    }
}
