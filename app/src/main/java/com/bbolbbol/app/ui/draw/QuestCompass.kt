package com.bbolbbol.app.ui.draw

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.view.Surface
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.bbolbbol.app.BuildConfig
import com.bbolbbol.app.ui.home.GeoPoint
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// =====================================================================================
// 퀘스트 나침반 (뽑기 결과 카드와 지도의 길잡이 카드, QuestCompassContent.kt). 지도를 열지 않아도 "저쪽으로 650m"를 화살표로 보여줌.
//   - 폰이 향한 방위: 회전 벡터 센서(TYPE_ROTATION_VECTOR)의 방위각(자북 기준) + GeomagneticField의 편각 → 진북 기준
//   - 장소 방위각: 내 위치에서 장소로 가는 처음 방향 (구면 삼각법, 직접 계산)
//   - 화살표 각도 = 장소 방위각 − 폰 방위. 흔들림은 저역 필터로 부드럽게 (0/360 경계를 넘을 때도 짧은 쪽으로)
//   - 센서가 없으면 화살표 없이 거리만. 정확도가 잠깐(HEADING_STALE_MS 안) 낮아지는 것은 마지막 방향을 그대로 둠 (실내에서 화살표가 깜빡이지 않게)
//   - 화살표는 새 각도로 바로 튀지 않고 짧은 쪽으로 돌아가며, 방향을 모를 때는 동그라미만 남기고 화살표를 흐리게 숨김 (글자가 옆으로 튀지 않게)
//   - 화살표를 믿기 어려울 때는 안내를 바꿈 (compassHint): GPS 오차보다 가까움, 위치가 부정확함, 주변 자석·금속(자기장 세기), 나침반 보정이 필요함
//   - 디버그 빌드에서 local.properties에 COMPASS_DEBUG=true를 적으면 카드 아래에 방위·편각·정확도·자기장 세기를 한 줄로 보여줌
//     (휴대폰에서 지도 앱의 방향과 견주어 원인을 가름. 시연용 APK도 디버그 빌드라서 기본은 안 보임)
// 카드가 보이는 동안만 센서를 켬 (화면이 안 보이면 끔). 위치는 홈·지도가 5초마다 받는 값
// =====================================================================================

/** 폰 방위를 부드럽게 하는 저역 필터 비율 (새 값을 이만큼 반영). 작을수록 부드럽지만 늦게 따라옴 */
internal const val HEADING_SMOOTHING = 0.15

/**
 * 폰 방위 저역 필터의 시간(ms). 이 시간마다 남은 차이의 약 63%를 따라감. 클수록 부드럽지만 늦게 따라옴.
 * 비율을 값마다 고정하면 센서가 값을 자주 보내는 폰(갤럭시 A13은 요청한 66ms가 아니라 8ms마다)에서
 * 필터가 거의 안 걸려 손떨림이 화살표에 그대로 나옴. 그래서 값 사이에 흐른 시간으로 비율을 정함
 */
internal const val HEADING_SMOOTHING_MS = 400.0

/** 지난 값에서 dtMs가 흘렀을 때 새 값을 반영할 비율 (smoothHeading의 alpha). 시간이 안 흐르거나 거꾸로면 0 */
internal fun headingAlpha(dtMs: Double): Double = 1 - exp(-max(dtMs, 0.0) / HEADING_SMOOTHING_MS)

/**
 * 이 정확도 이상일 때만 화살표를 보여줌. SensorManager.SENSOR_STATUS_ACCURACY_* 값:
 * 0 = UNRELIABLE, 1 = LOW, 2 = MEDIUM, 3 = HIGH. 휴대폰에서 화살표가 안 나오면 낮춰 봄
 */
internal const val MIN_COMPASS_ACCURACY = 2

/** 각도를 0 이상 360 미만으로 */
internal fun normalizeDegrees(degrees: Double): Double = ((degrees % 360) + 360) % 360

/** from에서 to로 가는 처음 방향. 진북에서 시계 방향 각도(0 이상 360 미만). 같은 점이면 0 */
internal fun bearingDegrees(from: GeoPoint, to: GeoPoint): Double {
    val lat1 = Math.toRadians(from.lat)
    val lat2 = Math.toRadians(to.lat)
    val dLng = Math.toRadians(to.lng - from.lng)
    val y = sin(dLng) * cos(lat2)
    val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLng)
    return normalizeDegrees(Math.toDegrees(atan2(y, x)))
}

/** 화살표 각도: 폰이 향한 방위(heading)에서 장소 방위각(bearing)까지 시계 방향 (0 = 폰 위쪽) */
internal fun arrowDegrees(bearing: Double, heading: Double): Double = normalizeDegrees(bearing - heading)

/** here에서 target을 가리키는 화살표 각도. 내 위치나 폰 방위를 모르면 null (화살표를 숨김) */
internal fun arrowTo(here: GeoPoint?, target: GeoPoint, heading: Double?): Double? {
    if (here == null || heading == null) return null
    return arrowDegrees(bearingDegrees(here, target), heading)
}

/**
 * 폰 방위를 부드럽게: prev에서 next 쪽으로 짧은 방향(−180~180도)으로 alpha만큼 옮김.
 * 359도 → 1도처럼 0/360 경계를 넘어도 반대로 한 바퀴 돌지 않음. prev가 없으면 next 그대로
 */
internal fun smoothHeading(prev: Double?, next: Double, alpha: Double = HEADING_SMOOTHING): Double {
    if (prev == null) return normalizeDegrees(next)
    val diff = ((next - prev) % 360 + 540) % 360 - 180
    return normalizeDegrees(prev + alpha * diff)
}

/**
 * 회전 행렬(기기 → 세계, 행 우선 3x3, 세계 축은 X=동 Y=북 Z=위)에서 폰이 향한 방위(자북 기준, 0 이상 360 미만).
 * 폰 위쪽(기기 Y축)을 땅에 눕힌 방향이 기본이고, 폰을 세울수록 뒷면(기기 −Z축) 방향을 더 섞음.
 *   - 눕혀 들면 위쪽 방향만 씀(SensorManager.getOrientation과 같은 값)
 *   - 세워 들면 위쪽이 하늘을 보니 뒷면 방향만 남음. getOrientation은 이때 위쪽 축이 땅에 거의 안 걸려 방위가 튐
 *   - 뒷면을 섞는 비율 = sin⁴(앞뒤 기울기). 옆으로 기울이면(roll) 뒷면이 옆을 가리키므로, 앞뒤로 세우지 않았을 때는 거의 안 섞음.
 *     예전에는 두 축을 같은 비율로 더해서 옆으로 50도 기울이면 방위가 40도 넘게 돌았음 (갤럭시 A13에서 측정)
 */
internal fun headingFromRotationMatrix(r: FloatArray): Double {
    val upward = r[7] * r[7] // 폰 위쪽이 하늘로 든 정도 sin²(앞뒤 기울기)
    val backWeight = upward * upward
    val east = r[1] - r[2] * backWeight
    val north = r[4] - r[5] * backWeight
    return normalizeDegrees(Math.toDegrees(atan2(east.toDouble(), north.toDouble())))
}

/** 센서 정확도(SensorEvent.accuracy)로 화살표를 보여줄지 */
internal fun compassReliable(accuracy: Int): Boolean = accuracy >= MIN_COMPASS_ACCURACY

/** 정확도가 낮아져도 이 시간(ms) 동안은 마지막으로 믿을 만했던 방향을 그대로 보여줌. 실내에서는 정확도가 수시로 오르내림 */
internal const val HEADING_STALE_MS = 3000L

/** 정확도가 낮은 값이 왔을 때 마지막 방향을 그대로 둘지. sinceReliableMs = 마지막으로 정확했던 값에서 지난 시간 */
internal fun keepLastHeading(sinceReliableMs: Long): Boolean = sinceReliableMs in 0..HEADING_STALE_MS

/** from에서 to로 짧은 쪽으로 돌 각도(−180 이상 180 미만). from은 360을 넘게 쌓인 값이어도 됨 (화살표를 한 바퀴 거꾸로 돌리지 않게) */
internal fun shortestTurn(from: Float, to: Float): Float = (((to - from) % 360f) + 540f) % 360f - 180f

/** 화살표가 새 각도를 따라가는 빠르기(ms). 이 시간마다 남은 각도의 약 63%를 좁힘. 작을수록 빠르게 따라감 */
internal const val ARROW_FOLLOW_MS = 120f

/**
 * 한 프레임 동안 화살표를 from에서 to 쪽으로 짧은 방향으로 옮긴 각도. dtMs = 지난 프레임에서 흐른 시간.
 * 프레임이 늦게 와도(dtMs가 커도) 같은 시간이면 같은 만큼 따라가고, 목표를 넘어가지 않음
 */
internal fun followArrow(from: Float, to: Float, dtMs: Float): Float =
    from + shortestTurn(from, to) * (1f - exp(-max(dtMs, 0f) / ARROW_FOLLOW_MS))

// ---- 화살표를 믿기 어려울 때의 안내 ----

/** 장소가 이 거리(m) 안이면 GPS 정확도와 상관없이 "거의 다 왔어요" */
internal const val NEAR_MIN_M = 30.0

/** 장소가 GPS 오차(Location.accuracy)의 이 배수 안이면 "거의 다 왔어요". 오차보다 가까우면 방향이 아무 쪽이나 나옴 */
internal const val NEAR_ACCURACY_FACTOR = 1.5

/** GPS 오차가 이 값(m)보다 크면 "위치가 정확하지 않아요" */
internal const val POOR_GPS_ACCURACY_M = 50f

/**
 * 안 좋은 상태(센서 정확도가 낮음, 자기장 세기가 이상함)가 이 시간(ms)을 넘게 이어지면 안내를 띄움. 잠깐 튀는 값에는 안내가 깜빡이지 않게.
 * 화살표를 숨기는 때(HEADING_STALE_MS)와 같아야 그 사이에 "방향을 잡는 중이에요"가 잠깐 끼지 않음
 */
internal const val COMPASS_NOTICE_MS = HEADING_STALE_MS

/** 띄운 안내는 괜찮은 상태가 이 시간(ms)을 넘게 이어져야 끔. 경계 근처에서 오르내리는 값에 안내가 켜졌다 꺼졌다 하지 않게 */
internal const val COMPASS_NOTICE_OFF_MS = 1500L

/** 자기장 세기를 정상으로 보는 범위 25~70µT (지구 자기장, 서울은 약 50µT). 이 범위를 벗어나면 주변 자석이나 금속의 영향으로 봄 (자석 케이스는 수백 µT 이상) */
internal const val FIELD_MIN_UT = 25f
internal const val FIELD_MAX_UT = 70f

/** 흐리게 보일 때 화살표의 불투명도 */
internal const val DIMMED_ARROW_ALPHA = 0.3f

/**
 * 장소가 GPS 오차보다 가까운지: 거리 ≤ max(min(오차, 50m) × 1.5, 30m). gpsAccuracyM = 위치의 오차(m), 모르면 null이고 30m만 봄.
 * 오차는 50m(POOR_GPS_ACCURACY_M)까지만 쳐서 기준이 75m를 넘지 않음. 오차가 400m라고 600m 밖에서 "거의 다 왔어요"라고 하지 않게
 */
internal fun nearTarget(distanceM: Double, gpsAccuracyM: Float?): Boolean =
    distanceM <= max(min(gpsAccuracyM ?: 0f, POOR_GPS_ACCURACY_M) * NEAR_ACCURACY_FACTOR, NEAR_MIN_M)

/** 위치가 부정확한지 (오차가 50m보다 큼). 오차를 모르면 부정확하다고 보지 않음 */
internal fun poorLocation(gpsAccuracyM: Float?): Boolean = gpsAccuracyM != null && gpsAccuracyM > POOR_GPS_ACCURACY_M

/** 안 좋은 상태가 안내를 띄울 만큼 오래 이어졌는지. forMs = 이어진 시간 (BadStreak) */
internal fun lastsTooLong(forMs: Long): Boolean = forMs > COMPASS_NOTICE_MS

/** 괜찮은 상태가 띄운 안내를 끌 만큼 오래 이어졌는지. forMs = 마지막으로 안 좋았던 값에서 지난 시간 */
internal fun settledLongEnough(forMs: Long): Boolean = forMs > COMPASS_NOTICE_OFF_MS

/** 지자기 센서(TYPE_MAGNETIC_FIELD) 값 x·y·z(µT)에서 자기장의 세기 */
internal fun fieldStrength(values: FloatArray): Float = sqrt(values[0] * values[0] + values[1] * values[1] + values[2] * values[2])

/** 자기장 세기(µT)가 정상 범위(25~70) 밖인지 */
internal fun fieldOutOfRange(microTesla: Float): Boolean = microTesla < FIELD_MIN_UT || microTesla > FIELD_MAX_UT

/**
 * 안 좋은 상태(센서 정확도가 낮음, 자기장 세기가 이상함)가 이어진 시간을 재고 안내를 켜고 끔. 센서 값이 올 때마다 update.
 *   - 켬: 안 좋은 상태가 3초(COMPASS_NOTICE_MS)를 넘게 이어짐. 마지막으로 괜찮았던 값부터 셈. 괜찮았던 적이 없으면 처음 받은 값부터
 *   - 끔: 괜찮은 상태가 1.5초(COMPASS_NOTICE_OFF_MS)를 넘게 이어짐. 마지막으로 안 좋았던 값부터 셈 (잠깐 괜찮아진 것으로는 끄지 않음)
 */
internal class BadStreak {
    private var goodAt: Long? = null // 마지막으로 괜찮았던 값(없으면 처음 받은 값)의 시각 (ns, SensorEvent.timestamp)
    private var badAt = 0L // 마지막으로 안 좋았던 값의 시각 (ns). 안내가 켜져 있을 때만 봄

    /** 안내를 띄울지 */
    var notice = false
        private set

    /** bad = 지금 값이 안 좋은지. 안 좋은 상태가 이어진 시간(ms)을 돌려줌. 괜찮으면 0 */
    fun update(bad: Boolean, timestampNs: Long): Long {
        if (!bad) {
            goodAt = timestampNs
            if (notice && settledLongEnough((timestampNs - badAt) / 1_000_000)) notice = false
            return 0
        }
        badAt = timestampNs
        val from = goodAt ?: timestampNs.also { goodAt = it }
        val badForMs = (timestampNs - from) / 1_000_000
        if (lastsTooLong(badForMs)) notice = true
        return badForMs
    }
}

/** 방향을 알 때 화살표를 어떻게 보일지 */
internal enum class ArrowLook { SHOWN, DIMMED, HIDDEN }

/** 나침반 줄의 안내. text = 화살표 옆의 글, arrow = 방향을 알 때 화살표를 어떻게 보일지 (방향을 모르면 어느 안내든 화살표가 없음) */
internal enum class CompassHint(val text: String, val arrow: ArrowLook) {
    /** GPS 오차보다 가까움. 화살표가 아무 쪽이나 가리키므로 숨김 */
    NEAR("거의 다 왔어요, 주변을 둘러보세요", ArrowLook.HIDDEN),

    /** 위치 오차가 큼. 화살표는 대강만 맞으므로 흐리게 */
    POOR_LOCATION("위치가 정확하지 않아요", ArrowLook.DIMMED),

    /** 자기장 세기가 이상함 (주변 자석·금속). 센서가 정확하다고 해도 방위가 틀릴 수 있어 흐리게 */
    MAGNET("자석·금속에서 떨어져 8자로 돌려 주세요", ArrowLook.DIMMED),

    /** 센서 정확도가 오래 낮음. 이때는 방위를 버려서 화살표가 없음 */
    CALIBRATE("휴대폰을 8자로 돌려 나침반을 맞춰 주세요", ArrowLook.HIDDEN),

    /** 아직 방향을 모름 */
    FINDING("방향을 잡는 중이에요", ArrowLook.HIDDEN),

    /** 화살표를 믿어도 됨 */
    FOLLOW("화살표 쪽으로 가면 돼요", ArrowLook.SHOWN),
}

/**
 * 나침반 줄에 보여줄 안내를 고름. 여러 개가 겹치면 앞의 것 하나만: 가까움 > 위치 부정확 > 자석 > 보정 > 방향 잡는 중 > 화살표 안내.
 * 위치로만 아는 안내(가까움, 위치 부정확)는 나침반 센서가 없는 폰에서도 나옴. 그 밖의 안내는 센서가 있을 때만이고, 없으면 null (거리만 보여줌).
 *   distanceM      : 내 위치에서 장소까지 거리
 *   gpsAccuracyM   : 위치의 오차(m). 모르면 null
 *   hasSensor      : 회전 벡터 센서가 있음
 *   sensorStuckLow : 회전 벡터 센서의 정확도가 LOW 이하로 3초 넘게 머묾
 *   fieldDisturbed : 자기장 세기가 25~70µT 밖으로 3초 넘게 머묾 (지자기 센서가 없으면 늘 false)
 *   hasArrow       : 화살표 각도를 앎 (폰 방위와 내 위치를 앎)
 */
internal fun compassHint(
    distanceM: Double,
    gpsAccuracyM: Float?,
    hasSensor: Boolean,
    sensorStuckLow: Boolean,
    fieldDisturbed: Boolean,
    hasArrow: Boolean,
): CompassHint? = when {
    nearTarget(distanceM, gpsAccuracyM) -> CompassHint.NEAR
    poorLocation(gpsAccuracyM) -> CompassHint.POOR_LOCATION
    !hasSensor -> null
    fieldDisturbed -> CompassHint.MAGNET
    sensorStuckLow -> CompassHint.CALIBRATE
    !hasArrow -> CompassHint.FINDING
    else -> CompassHint.FOLLOW
}

/**
 * 디버그 줄을 켰을 때만(COMPASS_DEBUG) 보여주는 센서 값. 모르는 값은 null.
 *   heading        : 폰이 향한 방위(진북 기준, 도). 화살표와 달리 정확도가 낮아도 값을 둠
 *   declination    : 편각(도). 동쪽이 +, 서울은 약 −9
 *   sensorAccuracy : 회전 벡터 센서의 정확도 (0 = UNRELIABLE ~ 3 = HIGH)
 *   fieldUt        : 자기장 세기(µT)
 */
internal data class CompassDebug(val heading: Int?, val declination: Float, val sensorAccuracy: Int?, val fieldUt: Int?)

/** 각도를 0~359의 정수로 (359.6도는 0도). 디버그 글자용이라 값이 깨져도(NaN) 예외를 던지지 않게 roundToInt 대신 Math.round를 씀 */
internal fun wholeDegrees(degrees: Double): Int = (Math.round(normalizeDegrees(degrees)) % 360).toInt()

/**
 * 디버그 줄을 켰을 때(COMPASS_DEBUG) 카드 아래에 보여주는 한 줄. 예: "방위 123° · 편각 -8.6° · 센서 3 · GPS ±12m · 장소 45° · 자기장 48µT". 모르는 값은 "-".
 * 방위가 지도 앱과 다르면 센서(자석·보정) 문제, 방위는 맞는데 화살표가 틀리면 위치(GPS)나 장소 방위각 문제.
 *   gpsAccuracyM = 위치의 오차(m), bearing = 내 위치에서 장소로 가는 방위각(도)
 */
internal fun compassDebugText(debug: CompassDebug, gpsAccuracyM: Float?, bearing: Double?): String = listOf(
    "방위 " + (debug.heading?.let { "$it°" } ?: "-"),
    "편각 ${"%.1f".format(Locale.ROOT, debug.declination)}°", // 기기 언어와 상관없이 소수점은 점으로
    "센서 ${debug.sensorAccuracy ?: "-"}",
    "GPS " + (gpsAccuracyM?.let { "±${Math.round(it)}m" } ?: "-"),
    "장소 " + (bearing?.let { "${wholeDegrees(it)}°" } ?: "-"),
    "자기장 " + (debug.fieldUt?.let { "${it}µT" } ?: "-"),
).joinToString(" · ")

/**
 * 나침반 상태.
 *   hasSensor      : 회전 벡터 센서가 있음
 *   heading        : 폰이 향한 방위(진북 기준). 정확도가 낮거나 아직 모르면 null
 *   sensorStuckLow : 센서 정확도가 LOW 이하로 3초 넘게 머묾 (8자로 돌려 보정해야 함). 정확해진 뒤 1.5초가 지나야 꺼짐
 *   fieldDisturbed : 자기장 세기가 정상 범위 밖으로 3초 넘게 머묾 (주변에 자석·금속). 범위 안으로 돌아온 뒤 1.5초가 지나야 꺼짐. 지자기 센서가 없으면 늘 false
 *   debug          : 디버그 줄을 켰을 때만 있는 센서 값
 */
internal data class CompassState(
    val hasSensor: Boolean,
    val heading: Double?,
    val sensorStuckLow: Boolean = false,
    val fieldDisturbed: Boolean = false,
    val debug: CompassDebug? = null,
)

/** 이 폰에 회전 벡터 센서가 있는지. 없으면 나침반 없이 거리만 */
private fun hasRotationVector(context: Context): Boolean =
    context.getSystemService(SensorManager::class.java)?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null

/**
 * 폰이 향한 방위(진북 기준). 이 함수가 화면에 있고 화면이 보이는 동안만 회전 벡터 센서를 켬.
 * 지자기 센서(TYPE_MAGNETIC_FIELD)도 같이 켜서 자기장의 세기를 잼 (주변 자석·금속 찾기). 없으면 그 검사만 건너뜀.
 * here = 내 위치. 자북과 진북의 차이(편각, 서울은 서쪽으로 약 9도)를 셀 때 씀. 모르면 편각 0.
 * debug = 디버그용 센서 값(CompassState.debug)도 채울지. 디버그 빌드에서 local.properties에 COMPASS_DEBUG=true를 적었을 때만
 */
@Composable
internal fun rememberCompass(here: Location?, debug: Boolean = BuildConfig.DEBUG && BuildConfig.COMPASS_DEBUG): CompassState {
    val context = LocalContext.current
    val view = LocalView.current
    val hasSensor = remember { hasRotationVector(context) }
    var heading by remember { mutableStateOf<Double?>(null) }
    var sensorStuckLow by remember { mutableStateOf(false) }
    var fieldDisturbed by remember { mutableStateOf(false) }
    // 디버그용 값. 정수로 맞춰 두어 값이 같으면 화면을 다시 그리지 않음
    var debugHeading by remember { mutableStateOf<Int?>(null) }
    var debugAccuracy by remember { mutableStateOf<Int?>(null) }
    var debugFieldUt by remember { mutableStateOf<Int?>(null) }
    // 위치가 바뀔 때(5초마다)만 다시 셈
    val declination = remember(here) {
        here?.let { GeomagneticField(it.latitude.toFloat(), it.longitude.toFloat(), it.altitude.toFloat(), System.currentTimeMillis()).declination }
            ?: 0f
    }
    val currentDeclination by rememberUpdatedState(declination)

    LifecycleResumeEffect(Unit) {
        val manager = context.getSystemService(SensorManager::class.java)
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val fieldSensor = manager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) // 없으면 자기장 검사를 건너뜀
        // 가로 화면이면 폰의 "위쪽"이 바뀌어서 좌표계를 화면에 맞춤. 화면을 돌리면 다시 보일 때(resume) 새로 읽음
        val displayRotation = view.display?.rotation ?: Surface.ROTATION_0
        val listener = if (manager != null && sensor != null) {
            object : SensorEventListener {
                private val matrix = FloatArray(9)
                private val remapped = FloatArray(9)
                private var smoothed: Double? = null
                private var smoothedAt = 0L // smoothed를 마지막으로 고친 값의 시각 (ns, SensorEvent.timestamp)
                private var debugSmoothed: Double? = null // 디버그용 방위. 정확도가 낮아도 이어서 셈
                private var debugSmoothedAt = 0L
                private val lowStreak = BadStreak() // 정확도가 낮은 상태가 이어진 시간 (마지막으로 정확했던 값부터)과 보정 안내
                private val fieldStreak = BadStreak() // 자기장 세기가 범위 밖인 상태가 이어진 시간과 자석 안내

                override fun onSensorChanged(event: SensorEvent) {
                    if (event.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) onField(event) else onRotation(event)
                }

                private fun onRotation(event: SensorEvent) {
                    val reliable = compassReliable(event.accuracy)
                    val lowForMs = lowStreak.update(!reliable, event.timestamp)
                    sensorStuckLow = lowStreak.notice
                    if (debug) {
                        debugAccuracy = event.accuracy
                        val alpha = headingAlpha((event.timestamp - debugSmoothedAt) / 1_000_000.0)
                        debugSmoothed = smoothHeading(debugSmoothed, trueNorth(event), alpha).also { debugHeading = wholeDegrees(it) }
                        debugSmoothedAt = event.timestamp
                    }
                    if (!reliable) {
                        // 잠깐 낮아진 것이면 마지막 방향을 그대로 둠. 오래 낮으면 화살표를 숨김
                        if (smoothed != null && keepLastHeading(lowForMs)) return
                        smoothed = null
                        heading = null
                        return
                    }
                    smoothed = smoothHeading(smoothed, trueNorth(event), headingAlpha((event.timestamp - smoothedAt) / 1_000_000.0))
                    smoothedAt = event.timestamp
                    heading = smoothed
                }

                /** 이 값에서 폰이 향한 방위 (진북 기준) */
                private fun trueNorth(event: SensorEvent): Double {
                    SensorManager.getRotationMatrixFromVector(matrix, event.values)
                    remapForDisplay(matrix, displayRotation, remapped)
                    val magnetic = headingFromRotationMatrix(remapped) // 자북 기준. 눕혀 들든 세워 들든 앞쪽 방향
                    return magnetic + currentDeclination
                }

                private fun onField(event: SensorEvent) {
                    val strength = fieldStrength(event.values)
                    fieldStreak.update(fieldOutOfRange(strength), event.timestamp)
                    fieldDisturbed = fieldStreak.notice
                    if (debug) debugFieldUt = Math.round(strength)
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }.also {
                manager.registerListener(it, sensor, SensorManager.SENSOR_DELAY_UI)
                // 세기는 3초 넘게 이상한지만 보면 되므로 느리게 받음
                if (fieldSensor != null) manager.registerListener(it, fieldSensor, SensorManager.SENSOR_DELAY_NORMAL)
            }
        } else {
            null
        }
        onPauseOrDispose {
            listener?.let { manager?.unregisterListener(it) } // 두 센서 모두 끔
            heading = null
            sensorStuckLow = false
            fieldDisturbed = false
            debugHeading = null
            debugAccuracy = null
            debugFieldUt = null
        }
    }
    val debugValues = if (debug) CompassDebug(debugHeading, declination, debugAccuracy, debugFieldUt) else null
    return CompassState(hasSensor, heading, sensorStuckLow, fieldDisturbed, debugValues)
}

/** 화면 회전(Surface.ROTATION_*)에 맞춰 회전 행렬의 좌표계를 바꿈 */
private fun remapForDisplay(matrix: FloatArray, rotation: Int, out: FloatArray) {
    val (x, y) = when (rotation) {
        Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
        Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
        Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
        else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
    }
    SensorManager.remapCoordinateSystem(matrix, x, y, out)
}

/**
 * 동그라미 안의 화살표. degrees = 폰 위쪽에서 시계 방향 각도 (arrowDegrees). 방향을 모르면 null.
 * 새 각도로 바로 튀지 않고 매 프레임 짧은 쪽으로 따라감 (followArrow). 방향을 모르면 동그라미는 그대로 두고 화살표만 흐리게 사라짐.
 * dimmed = 방향을 믿기 어려움 (위치가 부정확함, 주변에 자석). 화살표를 흐리게 보여줌
 *
 * 각도가 바뀔 때마다 애니메이션(animateTo)을 새로 시작하면 안 됨: 센서 값은 프레임보다 자주 와서(갤럭시 A13은 8ms마다)
 * 애니메이션이 첫 프레임(제자리)만 그리고 계속 다시 시작되어 화살표가 멈춰 있었음. 그래서 프레임마다 최신 각도 쪽으로 옮김
 */
@Composable
internal fun CompassArrow(degrees: Float?, modifier: Modifier = Modifier, dimmed: Boolean = false) {
    val color = MaterialTheme.colorScheme.primary
    // 돈 각도를 360에 묶지 않고 쌓아 둠. 359도 → 1도면 2도만 더 돌게 (거꾸로 한 바퀴 돌지 않게).
    // 그릴 때(Canvas)만 읽어서 값이 바뀌어도 다시 그리기만 하고 화면을 다시 짜지 않음
    var angle by remember { mutableFloatStateOf(degrees ?: 0f) }
    val latest by rememberUpdatedState(degrees)
    LaunchedEffect(Unit) {
        var showing = latest != null // 화살표가 보이는 중인지. 숨었다 다시 나올 때는 돌지 않고 바로 그 방향에서 나옴
        var lastFrameNs = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val target = latest
                when {
                    target == null -> showing = false
                    !showing -> {
                        angle += shortestTurn(angle, target)
                        showing = true
                    }
                    else -> angle = followArrow(angle, target, (now - lastFrameNs) / 1_000_000f)
                }
                lastFrameNs = now
            }
        }
    }
    val alpha by animateFloatAsState(
        when {
            degrees == null -> 0f
            dimmed -> DIMMED_ARROW_ALPHA
            else -> 1f
        },
        label = "compassAlpha",
    )
    Canvas(modifier.size(56.dp).background(MaterialTheme.colorScheme.surface, CircleShape)) {
        rotate(angle) {
            val w = size.width
            val h = size.height
            // 길쭉한 화살촉 (아래가 안쪽으로 파인 모양). 위쪽 끝이 가리키는 방향
            val arrow = Path().apply {
                moveTo(w * 0.5f, h * 0.15f)
                lineTo(w * 0.75f, h * 0.8f)
                lineTo(w * 0.5f, h * 0.66f)
                lineTo(w * 0.25f, h * 0.8f)
                close()
            }
            drawPath(arrow, color, alpha = alpha)
        }
    }
}
