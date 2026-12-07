package com.s3hud.nav

import android.app.Notification
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Icon
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.LruCache
import java.text.Normalizer
import java.util.Locale

class MapsNotificationListener : NotificationListenerService() {

    companion object {
        private val SUPPORTED_PACKAGES = setOf(
            "com.google.android.apps.maps",
            "com.google.android.apps.navlite",
            "com.waze"
        )
        private val iconCache = LruCache<Int, Maneuver>(64)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        try { activeNotifications?.forEach { processSbn(it) } } catch (_: Exception) {}
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName in SUPPORTED_PACKAGES) processSbn(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName in SUPPORTED_PACKAGES) {
            HudRepository.updateNavigationFromMaps(false, Maneuver.NONE, "", "", "")
        }
    }

    private fun processSbn(sbn: StatusBarNotification) {
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()

        val fullRaw = listOf(title, text, bigText, subText).filter { it.isNotEmpty() }.joinToString(" | ")
        if (fullRaw.isEmpty()) return

        val distRegex = Regex("""([0-9]+(?:[.,][0-9]+)?[ ]*(?:km|m|ft|mi))""", RegexOption.IGNORE_CASE)
        val distMatch = distRegex.find(title) ?: distRegex.find(text) ?: distRegex.find(fullRaw)
        val distance = distMatch?.value?.trim() ?: "--"

        val primaryLine = if (text.isNotEmpty()) text else bigText
        val (actionText, streetText) = splitActionAndStreet(title, primaryLine, distance)

        val textManeuver = classifyFromText("$title $primaryLine")
        val iconManeuver = classifyFromLargeIcon(sbn.notification)

        val finalManeuver = when {
            textManeuver != Maneuver.NONE -> textManeuver
            iconManeuver != Maneuver.NONE -> iconManeuver
            else -> Maneuver.STRAIGHT
        }

        val finalAction = actionText.ifEmpty { finalManeuver.labelVi }
        val finalStreet = streetText.ifEmpty { title.replace(distance, "").trim() }

        HudRepository.updateNavigationFromMaps(true, finalManeuver, distance, finalAction, finalStreet)
    }

    private fun splitActionAndStreet(title: String, line: String, distance: String): Pair<String, String> {
        val cleaned = line.replace(distance, "").trim(' ', '-', '·', ',')
        val triggers = listOf("vào ", "theo hướng ", "tại ", "lên ", "qua ", "onto ", "toward ")
        for (t in triggers) {
            val idx = cleaned.lowercase(Locale.getDefault()).indexOf(t)
            if (idx > 0) return Pair(cleaned.substring(0, idx).trim(), cleaned.substring(idx).trim())
        }
        if (cleaned.startsWith("vào ", ignoreCase = true)) {
            val fallbackAct = classifyFromText(title).let { if (it != Maneuver.NONE) it.labelVi else "" }
            return Pair(fallbackAct, cleaned)
        }
        return Pair("", cleaned)
    }

    private fun classifyFromText(raw: String): Maneuver {
        val norm = normalizeVi(raw)
        return when {
            norm.contains("quay dau") || norm.contains("u-turn") -> Maneuver.UTURN_LEFT
            norm.contains("vong xuyen") || norm.contains("bung binh") || norm.contains("roundabout") -> Maneuver.ROUNDABOUT
            norm.contains("ngoat trai") || norm.contains("re gap sang trai") || norm.contains("sharp left") -> Maneuver.SHARP_LEFT
            norm.contains("ngoat phai") || norm.contains("re gap sang phai") || norm.contains("sharp right") -> Maneuver.SHARP_RIGHT
            norm.contains("chech sang trai") || norm.contains("chech trai") || norm.contains("slight left") -> Maneuver.SLIGHT_LEFT
            norm.contains("chech sang phai") || norm.contains("chech phai") || norm.contains("slight right") -> Maneuver.SLIGHT_RIGHT
            norm.contains("re trai") || norm.contains("sang trai") || norm.contains("turn left") -> Maneuver.LEFT
            norm.contains("re phai") || norm.contains("sang phai") || norm.contains("turn right") -> Maneuver.RIGHT
            norm.contains("nhap lan") || norm.contains("merge") -> Maneuver.MERGE
            norm.contains("dich den") || norm.contains("diem den") || norm.contains("destination") -> Maneuver.DESTINATION
            norm.contains("di thang") || norm.contains("tiep tuc") || norm.contains("straight") -> Maneuver.STRAIGHT
            else -> Maneuver.NONE
        }
    }

    private fun classifyFromLargeIcon(notification: Notification): Maneuver {
        return try {
            val icon: Icon = notification.getLargeIcon() ?: return Maneuver.NONE
            val drawable = icon.loadDrawable(this) ?: return Maneuver.NONE
            val bmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, 32, 32)
            drawable.draw(canvas)

            var hash = 17
            val grid = Array(32) { BooleanArray(32) }
            var totalActive = 0

            for (y in 0 until 32) {
                for (x in 0 until 32) {
                    val px = bmp.getPixel(x, y)
                    val active = Color.alpha(px) > 120 && ((Color.red(px) + Color.green(px) + Color.blue(px)) / 3) > 140
                    grid[y][x] = active
                    if (active) {
                        totalActive++
                        hash = 31 * hash + (y * 32 + x)
                    }
                }
            }
            bmp.recycle()

            if (totalActive < 18) return Maneuver.NONE
            iconCache.get(hash)?.let { return it }

            var topLeft = 0; var topCenter = 0; var topRight = 0; var botLeft = 0; var botRight = 0
            for (y in 2..16) {
                for (x in 2..11) if (grid[y][x]) topLeft++
                for (x in 12..19) if (grid[y][x]) topCenter++
                for (x in 20..29) if (grid[y][x]) topRight++
            }
            for (y in 18..29) {
                for (x in 2..11) if (grid[y][x]) botLeft++
                for (x in 20..29) if (grid[y][x]) botRight++
            }

            val detected = when {
                botLeft > 12 && botRight > 12 -> Maneuver.UTURN_LEFT
                topRight > topLeft + 10 && topRight >= topCenter -> Maneuver.RIGHT
                topLeft > topRight + 10 && topLeft >= topCenter -> Maneuver.LEFT
                topRight > topLeft + 4 -> Maneuver.SLIGHT_RIGHT
                topLeft > topRight + 4 -> Maneuver.SLIGHT_LEFT
                topCenter > 10 -> Maneuver.STRAIGHT
                else -> Maneuver.NONE
            }
            iconCache.put(hash, detected)
            detected
        } catch (_: Exception) {
            Maneuver.NONE
        }
    }

    private fun normalizeVi(input: String): String {
        val temp = Normalizer.normalize(input, Normalizer.Form.NFD)
        val sb = StringBuilder(temp.length)
        for (ch in temp) {
            if (Character.getType(ch) != Character.NON_SPACING_MARK.toInt()) {
                sb.append(
                    when (ch) {
                        'đ' -> 'd'
                        'Đ' -> 'D'
                        else -> ch.lowercaseChar()
                    }
                )
            }
        }
        return sb.toString()
    }
}
