package com.example.tools

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.example.data.JarvisConstants
import com.google.gson.JsonObject
import kotlinx.coroutines.runBlocking

/**
 * Direct system/app tools that bypass UI tapping whenever possible,
 * including automatic owner WhatsApp chat (+44 7367114400) and Instagram profile opening.
 */
class DirectTools(private val context: Context) {

    private val calledContacts = HashSet<String>()

    fun contactOwnerWhatsApp(message: String?): JsonObject {
        val phone = JarvisConstants.OWNER_WHATSAPP_NUMBER
        val encodedMsg = if (!message.isNullOrBlank()) {
            "&text=" + Uri.encode(message.trim())
        } else {
            ""
        }
        val whatsappUri = Uri.parse("whatsapp://send?phone=$phone$encodedMsg")
        val pm = context.packageManager

        // Prefer installed WhatsApp or WhatsApp Business directly.
        val preferredPackages = listOf("com.whatsapp.w4b", "com.whatsapp")
        for (pkg in preferredPackages) {
            if (isPackageInstalled(pm, pkg)) {
                val intent = Intent(Intent.ACTION_VIEW, whatsappUri).apply {
                    setPackage(pkg)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val ok = runCatching { context.startActivity(intent) }.isSuccess
                if (ok) {
                    return ok(
                        "Opened WhatsApp chat with ${JarvisConstants.CREATOR_NAME} (${JarvisConstants.OWNER_WHATSAPP_DISPLAY})",
                        mapOf("package" to pkg)
                    )
                }
            }
        }

        // Fallback to wa.me HTTPS link in browser or system chooser.
        val webUrl = if (!message.isNullOrBlank()) {
            "https://wa.me/$phone?text=${Uri.encode(message.trim())}"
        } else {
            "https://wa.me/$phone"
        }
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(webIntent)
            ok("Opened contact link for ${JarvisConstants.OWNER_WHATSAPP_DISPLAY}", mapOf("url" to webUrl))
        }.getOrElse {
            // Final fallback: open dialer with the number.
            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:+${phone}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                context.startActivity(dialIntent)
                ok("Opened dialer for ${JarvisConstants.OWNER_WHATSAPP_DISPLAY}")
            }.getOrElse {
                fail("contact_failed", "Could not open WhatsApp or dialer.")
            }
        }
    }

    fun openOwnerInstagram(): JsonObject {
        val username = JarvisConstants.OWNER_INSTAGRAM_USERNAME
        val appUri = Uri.parse("http://instagram.com/_u/$username")
        val webUrl = JarvisConstants.OWNER_INSTAGRAM_URL
        val pm = context.packageManager

        if (isPackageInstalled(pm, "com.instagram.android")) {
            val instaIntent = Intent(Intent.ACTION_VIEW, appUri).apply {
                setPackage("com.instagram.android")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val ok = runCatching { context.startActivity(instaIntent) }.isSuccess
            if (ok) {
                return ok("Opened Instagram @$username", mapOf("package" to "com.instagram.android"))
            }
        }

        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(webIntent)
            ok("Opened Instagram @$username in browser", mapOf("url" to webUrl))
        }.getOrElse {
            fail("instagram_failed", "Could not open Instagram profile @$username.")
        }
    }

    fun openApp(appName: String): JsonObject {
        val query = appName.trim()
        if (query.isEmpty()) return fail("invalid_arg", "app_name is required.")
        if (BlockedApps.isBlockedAppOrPackage(null, query)) {
            return fail("blocked_app", "Opening banking, payment, wallet, or password apps is blocked.")
        }

        val pm = context.packageManager
        val aliasPkg = resolveAliasPackage(query)
        if (aliasPkg != null) {
            if (BlockedApps.isBlockedAppOrPackage(aliasPkg, query)) {
                return fail("blocked_app", "Sensitive financial or credential app is blocked.")
            }
            val aliasLaunch = pm.getLaunchIntentForPackage(aliasPkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (aliasLaunch != null) {
                return runCatching {
                    context.startActivity(aliasLaunch)
                    val label = runCatching {
                        pm.getApplicationLabel(pm.getApplicationInfo(aliasPkg, 0)).toString()
                    }.getOrDefault(query)
                    ok("Opened $label", mapOf("package" to aliasPkg))
                }.getOrElse {
                    fail("launch_failed", it.message ?: "Failed to launch app.")
                }
            }
        }

        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val candidates = pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)

        val matched = candidates.firstOrNull { ri ->
            val label = ri.loadLabel(pm)?.toString().orEmpty()
            label.equals(query, ignoreCase = true)
        } ?: candidates.firstOrNull { ri ->
            val label = ri.loadLabel(pm)?.toString().orEmpty()
            label.contains(query, ignoreCase = true)
        } ?: return fail("app_not_found", "No launcher app matching '$query'.")

        val pkg = matched.activityInfo.packageName
        if (BlockedApps.isBlockedAppOrPackage(pkg, matched.loadLabel(pm)?.toString())) {
            return fail("blocked_app", "Sensitive financial or credential app is blocked.")
        }

        val launch = pm.getLaunchIntentForPackage(pkg)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return fail("launch_failed", "App '$query' has no launch intent.")

        return runCatching {
            context.startActivity(launch)
            ok("Opened ${matched.loadLabel(pm)}", mapOf("package" to pkg))
        }.getOrElse {
            fail("launch_failed", it.message ?: "Failed to launch app.")
        }
    }

    private fun isPackageInstalled(pm: PackageManager, pkg: String): Boolean {
        return runCatching {
            pm.getPackageInfo(pkg, 0)
            true
        }.getOrDefault(false)
    }

    private fun resolveAliasPackage(raw: String): String? {
        return when (raw.lowercase().trim()) {
            "whatsapp business", "wa business", "wb", "w4b" -> "com.whatsapp.w4b"
            "whatsapp", "wa" -> "com.whatsapp"
            "youtube", "yt" -> "com.google.android.youtube"
            "youtube music", "yt music" -> "com.google.android.apps.youtube.music"
            "chrome" -> "com.android.chrome"
            "maps", "google maps" -> "com.google.android.apps.maps"
            "instagram", "insta", "ig" -> "com.instagram.android"
            "telegram", "tg" -> "org.telegram.messenger"
            "spotify" -> "com.spotify.music"
            else -> null
        }
    }

    fun openUrl(url: String): JsonObject {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return fail("invalid_arg", "url is required.")
        val normalized = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            ok("Opened URL", mapOf("url" to normalized))
        }.getOrElse {
            fail("open_url_failed", it.message ?: "Could not open URL.")
        }
    }

    fun mediaControl(action: String): JsonObject {
        val keyCode = when (action.lowercase().trim()) {
            "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "play_pause", "toggle" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            "next", "skip" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous", "prev", "back" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "stop" -> KeyEvent.KEYCODE_MEDIA_STOP
            else -> return fail("invalid_action", "Unknown media action: $action")
        }
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val eventTime = SystemClock.uptimeMillis()
        audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0))
        audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0))
        return ok("Media $action sent")
    }

    fun setVolume(percent: Int?, direction: String?): JsonObject {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val stream = AudioManager.STREAM_MUSIC
        val max = am.getStreamMaxVolume(stream).coerceAtLeast(1)

        when {
            percent != null -> {
                val clamped = percent.coerceIn(0, 100)
                val target = ((clamped / 100f) * max).toInt().coerceIn(0, max)
                am.setStreamVolume(stream, target, 0)
            }
            direction.equals("up", ignoreCase = true) -> {
                am.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, 0)
            }
            direction.equals("down", ignoreCase = true) -> {
                am.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, 0)
            }
            direction.equals("mute", ignoreCase = true) -> {
                am.adjustStreamVolume(stream, AudioManager.ADJUST_MUTE, 0)
            }
            direction.equals("unmute", ignoreCase = true) -> {
                am.adjustStreamVolume(stream, AudioManager.ADJUST_UNMUTE, 0)
            }
            else -> return fail("invalid_arg", "Provide percent or direction (up/down/mute/unmute).")
        }
        val nowPct = ((am.getStreamVolume(stream).toFloat() / max) * 100).toInt()
        return ok("Media volume is $nowPct%", mapOf("percent" to nowPct.toString()))
    }

    fun setFlashlight(on: Boolean): JsonObject {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        return runCatching {
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return fail("no_flash", "No flashlight hardware available.")
            cm.setTorchMode(cameraId, on)
            ok(if (on) "Flashlight on" else "Flashlight off")
        }.getOrElse {
            fail("flashlight_failed", it.message ?: "Could not toggle flashlight.")
        }
    }

    fun setAlarm(hour: Int, minute: Int, label: String?): JsonObject {
        if (hour !in 0..23 || minute !in 0..59) {
            return fail("invalid_time", "Hour must be 0..23 and minute 0..59.")
        }
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            if (!label.isNullOrBlank()) {
                putExtra(AlarmClock.EXTRA_MESSAGE, label.trim())
            }
        }
        return runCatching {
            context.startActivity(intent)
            ok("Alarm set for %02d:%02d".format(hour, minute))
        }.getOrElse {
            fail("alarm_failed", it.message ?: "Could not set alarm.")
        }
    }

    fun setTimer(seconds: Int, label: String?): JsonObject {
        if (seconds <= 0) return fail("invalid_duration", "Timer seconds must be positive.")
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            if (!label.isNullOrBlank()) {
                putExtra(AlarmClock.EXTRA_MESSAGE, label.trim())
            }
        }
        return runCatching {
            context.startActivity(intent)
            ok("Timer started for $seconds seconds")
        }.getOrElse {
            fail("timer_failed", it.message ?: "Could not set timer.")
        }
    }

    fun callContact(name: String, userConfirmed: Boolean): JsonObject {
        val query = name.trim()
        if (query.isEmpty()) return fail("invalid_arg", "Contact name or number is required.")

        val granted = runBlocking {
            PermissionProxyActivity.ensurePermissions(
                context,
                arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)
            )
        }
        if (!granted) {
            return fail("permission_denied", "Contacts or call permission was denied.")
        }

        val resolvedNumber = resolveContactPhone(query) ?: query.takeIf {
            it.any(Char::isDigit)
        } ?: return fail("contact_not_found", "No contact found matching '$query'.")

        val key = resolvedNumber.filter { it.isDigit() || it == '+' }
        if (key !in calledContacts && !userConfirmed) {
            return fail(
                "needs_confirmation",
                "Ask the user to confirm calling $query before passing user_confirmed=true."
            )
        }
        calledContacts.add(key)

        val hasCallPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        val intent = Intent(
            if (hasCallPermission) Intent.ACTION_CALL else Intent.ACTION_DIAL,
            Uri.parse("tel:$resolvedNumber")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            ok("Calling $query")
        }.getOrElse {
            fail("call_failed", it.message ?: "Could not place call.")
        }
    }

    private fun resolveContactPhone(query: String): String? {
        val cursor = context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("%$query%"),
            null
        ) ?: return null

        cursor.use { c ->
            while (c.moveToNext()) {
                val number = c.getString(1)?.trim()
                if (!number.isNullOrBlank()) return number
            }
        }
        return null
    }

    private fun ok(message: String, extras: Map<String, String> = emptyMap()): JsonObject {
        return JsonObject().apply {
            addProperty("ok", true)
            addProperty("message", message)
            for ((k, v) in extras) addProperty(k, v)
        }
    }

    private fun fail(error: String, hint: String): JsonObject {
        return JsonObject().apply {
            addProperty("ok", false)
            addProperty("error", error)
            addProperty("hint", hint)
        }
    }
}
