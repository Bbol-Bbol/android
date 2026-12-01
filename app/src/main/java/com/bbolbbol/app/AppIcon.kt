package com.bbolbbol.app

import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import java.util.concurrent.TimeUnit

// =====================================================================================
// 런처 아이콘 바꾸기. 도착 인증 없이 이틀이 지날 때마다 발바닥 캐릭터가 한 단계씩 기운이 빠지다 쓰러지고, 인증하면 다시 뜀
//   - 아이콘 5개는 AndroidManifest.xml의 activity-alias (.Icon0 ~ .Icon4). 한 번에 하나만 켬
//     그림은 tools/paw_icon/render.sh가 만듦 (res/mipmap-xxxhdpi/ic_launcher_0 ~ 4_foreground.webp)
//   - 아이콘은 모두 LauncherActivity(맨 아래)를 거쳐 MainActivity를 엶
//   - 앱을 안 켜는 동안에 바뀌어야 해서, 다음 단계가 될 시각에 알람(AlarmManager)을 맞춰 둠
//   - 마지막 인증 시각은 이 기기에만 저장함 (다른 기기에서 한 인증은 모름)
// =====================================================================================
object AppIcon {
    /** 아이콘 단계 수 (0 = 기운 넘침, 1 = 평소, 2 = 기운 빠짐, 3 = 지침, 4 = 쓰러짐) */
    private const val STAGES = 5

    /** 도착 인증 없이 이만큼 지날 때마다 한 단계씩 기운이 빠짐 (8일이면 쓰러짐) */
    private val STAGE_MS = TimeUnit.DAYS.toMillis(2)
    private const val LAST_PROGRESS = "lastProgress"

    private lateinit var context: Context

    /** 앱이 켜질 때 한 번 부름 (BbolApp) */
    fun init(context: Context) {
        this.context = context.applicationContext
    }

    /** 도착 인증에 성공했을 때 부름 */
    fun onProgress() {
        prefs().edit().putLong(LAST_PROGRESS, System.currentTimeMillis()).apply()
        sync()
    }

    /** 마지막 인증 뒤 지난 시간(ms) → 아이콘 단계. 마지막 단계에서 멈춤 */
    internal fun iconStage(idleMs: Long): Int = (idleMs / STAGE_MS).coerceIn(0, STAGES - 1L).toInt()

    /**
     * 마지막 인증 시각에 맞는 아이콘을 켜고, 다음 단계가 될 시각에 알람을 맞춤.
     * 화면을 열 때(MainActivity), 알람이 울릴 때, 인증했을 때 부름
     */
    fun sync() {
        val now = System.currentTimeMillis()
        // 저장된 시각이 없으면(처음 켬) 지금부터 셈
        val last = prefs().getLong(LAST_PROGRESS, 0L).takeIf { it > 0 }
            ?: now.also { prefs().edit().putLong(LAST_PROGRESS, it).apply() }
        val stage = iconStage(now - last)
        // 켜는 쪽을 먼저. 잠깐이라도 아이콘이 하나도 없으면 런처가 홈 화면의 바로가기를 지움
        enable(stage, true)
        repeat(STAGES) { if (it != stage) enable(it, false) }
        if (stage < STAGES - 1) {
            // ponytail: 기기를 재부팅하면 알람이 지워져서 앱을 다시 켤 때까지 안 바뀜. 필요하면 BOOT_COMPLETED 리시버 추가
            val alarm = PendingIntent.getBroadcast(
                context, 0, Intent(context, IdleIconReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            context.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, last + (stage + 1) * STAGE_MS, alarm)
        }
    }

    private fun prefs() = context.getSharedPreferences("app_icon", Context.MODE_PRIVATE)

    private fun enable(stage: Int, on: Boolean) = context.packageManager.setComponentEnabledSetting(
        ComponentName(context, "com.bbolbbol.app.Icon$stage"),
        if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
        PackageManager.DONT_KILL_APP, // 아이콘을 바꿔도 켜져 있는 앱은 끄지 않음
    )
}

/**
 * 런처 아이콘을 누르면 열리는 곳. 화면 없이 MainActivity만 띄우고 바로 끝남.
 * 아이콘을 바꾸면(alias를 끄면) 안드로이드가 그 alias로 시작한 작업(task)을 닫아서, 쓰고 있던 앱이 꺼져 버림.
 * 그래서 MainActivity를 alias와 상관없는 작업으로 따로 띄움 (매니페스트의 taskAffinity=""와 아래 NEW_TASK)
 */
class LauncherActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }
}

/** 다음 단계가 될 시각에 맞춰 둔 알람을 받음 */
class IdleIconReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = AppIcon.sync()
}
