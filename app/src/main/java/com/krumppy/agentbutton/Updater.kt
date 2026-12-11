package com.krumppy.agentbutton

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** GitHub Releases의 최신 APK를 받아 앱 안에서 바로 설치한다 */
object Updater {
    private const val BASE = "https://github.com/krumppycho-alt/Agent-button-app/releases/download/latest/"
    private const val VERSION_URL = BASE + "version.json"
    private const val APK_URL = BASE + "agent-button.apk"

    private val main = Handler(Looper.getMainLooper())

    fun currentVersion(ctx: Context): Pair<Long, String> {
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
        return code to (info.versionName ?: "")
    }

    private fun open(url: String): HttpURLConnection {
        var u = URL(url)
        repeat(5) {
            val c = (u.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "AgentButton")
            }
            val code = c.responseCode
            if (code in 300..399) {
                val loc = c.getHeaderField("Location") ?: throw IllegalStateException("redirect without location")
                c.disconnect()
                u = URL(u, loc)
            } else {
                if (code != 200) throw IllegalStateException("HTTP $code")
                return c
            }
        }
        throw IllegalStateException("too many redirects")
    }

    /** 업데이트 확인 → 새 버전이 있으면 물어보고 → 받아서 설치 */
    fun check(activity: Activity) {
        Trigger.toast(activity, "새 버전을 확인하는 중이에요")
        Thread {
            try {
                val json = open(VERSION_URL).inputStream.bufferedReader().use { it.readText() }
                val o = JSONObject(json)
                val latestCode = o.getLong("versionCode")
                val latestName = o.optString("versionName")
                val (curCode, curName) = currentVersion(activity)
                main.post {
                    if (activity.isFinishing) return@post
                    if (latestCode <= curCode) {
                        AlertDialog.Builder(activity)
                            .setMessage("이미 최신 버전이에요 ($curName).")
                            .setPositiveButton("확인", null).show()
                    } else {
                        AlertDialog.Builder(activity)
                            .setTitle("새 버전 $latestName")
                            .setMessage("지금 $curName 이에요. 받아서 설치할까요?")
                            .setPositiveButton("설치") { _, _ -> downloadAndInstall(activity) }
                            .setNegativeButton("나중에", null).show()
                    }
                }
            } catch (e: Exception) {
                main.post { Trigger.toast(activity, "업데이트 확인 실패: ${e.message}") }
            }
        }.start()
    }

    private fun downloadAndInstall(activity: Activity) {
        val pm = activity.packageManager
        if (!pm.canRequestPackageInstalls()) {
            Trigger.toast(activity, "이 앱의 '출처를 알 수 없는 앱 설치'를 허용한 뒤 다시 눌러 주세요")
            activity.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + activity.packageName))
            )
            return
        }
        Trigger.toast(activity, "새 버전을 받는 중이에요")
        Thread {
            try {
                val file = File(activity.cacheDir, "update.apk")
                open(APK_URL).inputStream.use { input -> file.outputStream().use { input.copyTo(it) } }
                install(activity, file)
            } catch (e: Exception) {
                main.post { Trigger.toast(activity, "받기 실패: ${e.message}") }
            }
        }.start()
    }

    private fun install(ctx: Context, apk: File) {
        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("agent-button.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val pi = PendingIntent.getBroadcast(
                ctx, id, Intent(ctx, InstallResultReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            session.commit(pi.intentSender)
        }
    }
}

/** 설치 진행 결과를 받는다. 사용자 확인이 필요하면 안드로이드 설치 확인 화면을 띄운다 */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(confirm)
            }
            PackageInstaller.STATUS_SUCCESS -> Trigger.toast(ctx, "업데이트했어요")
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "알 수 없는 오류"
                Trigger.toast(ctx, "설치 실패: $msg")
            }
        }
    }
}
