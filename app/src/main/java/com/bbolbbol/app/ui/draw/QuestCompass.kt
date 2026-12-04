package com.bbolbbol.app.ui.draw

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.view.Surface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.bbolbbol.app.ui.home.GeoPoint
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

// =====================================================================================
// 퀘스트 나침반 (뽑기 결과 카드와 지도의 길잡이 카드, QuestCompassContent.kt). 지도를 열지 않아도 "저쪽으로 650m"를 화살표로 보여줌.
//   - 폰이 향한 방위: 회전 벡터 센서(TYPE_ROTATION_VECTOR)의 방위각(자북 기준) + GeomagneticField의 편각 → 진북 기준
//   - 장소 방위각: 내 위치에서 장소로 가는 처음 방향 (구면 삼각법, 직접 계산)
//   - 화살표 각도 = 장소 방위각 − 폰 방위. 흔들림은 저역 필터로 부드럽게 (0/360 경계를 넘을 때도 짧은 쪽으로)
//   - 센서가 없으면 화살표 없이 거리만. 정확도가 잠깐(HEADING_STALE_MS 안) 낮아지는 것은 마지막 방향을 그대로 둠 (실내에서 화살표가 깜빡이지 않게)
//   - 화살표는 새 각도로 바로 튀지 않고 짧은 쪽으로 돌아가며, 방향을 모를 때는 동그라미만 남기고 화살표를 흐리게 숨김 (글자가 옆으로 튀지 않게)
// 카드가 보이는 동안만 센서를 켬 (화면이 안 보이면 끔). 위치는 홈·지도가 5초마다 받는 값
// =====================================================================================

/** 폰 방위를 부드럽게 하는 저역 필터 비율 (새 값을 이만큼 반영). 작을수록 부드럽지만 늦게 따라옴 */
internal const val HEADING_SMOOTHING = 0.15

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
 * 폰 위쪽(기기 Y축)과 폰 뒷면(기기 −Z축)을 더한 방향을 땅에 눕혀서 잼.
 *   - 눕혀 들면 뒷면이 땅을 보니 위쪽 방향만 남음(SensorManager.getOrientation과 같은 값)
 *   - 세워 들면 위쪽이 하늘을 보니 뒷면 방향만 남음. getOrientation은 이때 위쪽 축이 땅에 거의 안 걸려 방위가 튐
 *   - 그 사이 기울기에서도 두 축이 같은 앞쪽을 가리켜 어느 자세든 흔들리지 않음
 */
internal fun headingFromRotationMatrix(r: FloatArray): Double {
    val east = r[1] - r[2]
    val north = r[4] - r[5]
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

/** 나침반 상태. hasSensor = 회전 벡터 센서가 있음, heading = 폰이 향한 방위(진북 기준). 정확도가 낮거나 아직 모르면 null */
internal data class CompassState(val hasSensor: Boolean, val heading: Double?)

/** 이 폰에 회전 벡터 센서가 있는지. 없으면 나침반 없이 거리만 */
private fun hasRotationVector(context: Context): Boolean =
    context.getSystemService(SensorManager::class.java)?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null

/**
 * 폰이 향한 방위(진북 기준). 이 함수가 화면에 있고 화면이 보이는 동안만 회전 벡터 센서를 켬.
 * here = 내 위치. 자북과 진북의 차이(편각, 서울은 서쪽으로 약 9도)를 셀 때 씀. 모르면 편각 0
 */
@Composable
internal fun rememberCompass(here: Location?): CompassState {
    val context = LocalContext.current
    val view = LocalView.current
    val hasSensor = remember { hasRotationVector(context) }
    var heading by remember { mutableStateOf<Double?>(null) }
    // 위치가 바뀔 때(5초마다)만 다시 셈
    val declination = remember(here) {
        here?.let { GeomagneticField(it.latitude.toFloat(), it.longitude.toFloat(), it.altitude.toFloat(), System.currentTimeMillis()).declination }
            ?: 0f
    }
    val currentDeclination by rememberUpdatedState(declination)

    LifecycleResumeEffect(Unit) {
        val manager = context.getSystemService(SensorManager::class.java)
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        // 가로 화면이면 폰의 "위쪽"이 바뀌어서 좌표계를 화면에 맞춤. 화면을 돌리면 다시 보일 때(resume) 새로 읽음
        val displayRotation = view.display?.rotation ?: Surface.ROTATION_0
        val listener = if (manager != null && sensor != null) {
            object : SensorEventListener {
                private val matrix = FloatArray(9)
                private val remapped = FloatArray(9)
                private var smoothed: Double? = null
                private var reliableAt = 0L // 마지막으로 정확했던 값의 시각(ns, SensorEvent.timestamp)

                override fun onSensorChanged(event: SensorEvent) {
                    if (!compassReliable(event.accuracy)) {
                        // 잠깐 낮아진 것이면 마지막 방향을 그대로 둠. 오래 낮으면 화살표를 숨김
                        if (smoothed != null && keepLastHeading((event.timestamp - reliableAt) / 1_000_000)) return
                        smoothed = null
                        heading = null
                        return
                    }
                    reliableAt = event.timestamp
                    SensorManager.getRotationMatrixFromVector(matrix, event.values)
                    remapForDisplay(matrix, displayRotation, remapped)
                    val magnetic = headingFromRotationMatrix(remapped) // 자북 기준. 눕혀 들든 세워 들든 앞쪽 방향
                    smoothed = smoothHeading(smoothed, magnetic + currentDeclination)
                    heading = smoothed
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }.also { manager.registerListener(it, sensor, SensorManager.SENSOR_DELAY_UI) }
        } else {
            null
        }
        onPauseOrDispose {
            listener?.let { manager?.unregisterListener(it) }
            heading = null
        }
    }
    return CompassState(hasSensor, heading)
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
 * 새 각도로 바로 튀지 않고 짧은 쪽으로 부드럽게 돎. 방향을 모르면 동그라미는 그대로 두고 화살표만 흐리게 사라짐
 */
@Composable
internal fun CompassArrow(degrees: Float?, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    // 돈 각도를 360에 묶지 않고 쌓아 둠. 359도 → 1도면 2도만 더 돌게 (애니메이션이 거꾸로 한 바퀴 돌지 않게)
    val angle = remember { Animatable(degrees ?: 0f) }
    var showing by remember { mutableStateOf(degrees != null) } // 화살표가 보이는 중인지. 숨었다 다시 나올 때는 돌지 않고 바로 그 방향에서 나옴
    LaunchedEffect(degrees) {
        if (degrees == null) {
            showing = false
            return@LaunchedEffect
        }
        val target = angle.targetValue + shortestTurn(angle.targetValue, degrees)
        if (showing) {
            angle.animateTo(target, spring(stiffness = Spring.StiffnessLow)) // 새 값이 오면 이어서 그쪽으로 돎 (속도 유지)
        } else {
            angle.snapTo(target)
            showing = true
        }
    }
    val alpha by animateFloatAsState(if (degrees != null) 1f else 0f, label = "compassAlpha")
    Canvas(modifier.size(56.dp).background(MaterialTheme.colorScheme.surface, CircleShape)) {
        rotate(angle.value) {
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
