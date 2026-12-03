package com.bbolbbol.app.ui.userquest

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.location.Location
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.Composable
import com.bbolbbol.app.ui.map.rememberMyLocation
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.Priority
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

// 퀘스트 인증에 쓰는 위치 도우미.
// 지도 화면(MapScreen.kt)의 freshLocation이 private이라 같은 내용을 여기에 따로 둠 (나중에 하나로 합칠 후보).
// 위치 권한 확인(granted)과 거리 글자(distanceText)는 지도 화면의 것을 그대로 씀.
// 내 위치 받기(rememberFineLocation)는 팀 공용 rememberMyLocation(MapScreen.kt)에서 정확한 새 위치만 꺼내 씀

/**
 * 화면이 보이는 동안 5초마다 받는 내 위치. 정확한 위치 권한이 있고 새로 받은 위치일 때만 값이 있음 (없으면 null).
 * 여기서는 권한을 요청하지 않음. 대략적인 위치나 기기가 기억하던 옛 위치는 쓰지 않음 (MyLocationState.precise)
 */
@Composable
internal fun rememberFineLocation(): Location? = rememberMyLocation().precise

/** 지금 위치를 새로 받음. 10초 안에 못 받으면 null */
@SuppressLint("MissingPermission") // [도착 인증하기]는 정확한 위치 권한이 있을 때만 부름
internal suspend fun FusedLocationProviderClient.freshLocation(): Location? = suspendCancellableCoroutine { continuation ->
    val request = CurrentLocationRequest.Builder()
        .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
        .setMaxUpdateAgeMillis(0) // 0 = 몇 초 전에 받아 둔 위치를 다시 쓰지 않음 (기본값은 다시 씀)
        .setDurationMillis(10_000)
        .build()
    getCurrentLocation(request, null)
        .addOnCompleteListener { task -> continuation.resume(task.takeIf { it.isSuccessful }?.result) }
}

/** 내 위치에서 (lat, lng)까지의 거리(m) */
internal fun Location.metersTo(lat: Double, lng: Double): Float =
    FloatArray(1).also { Location.distanceBetween(latitude, longitude, lat, lng, it) }[0]

/** 앱 정보 설정 화면을 엶. 시스템 권한 창을 더 띄울 수 없을 때 거기서 위치 권한을 허용하게 함 */
internal fun openAppSettings(context: Context) {
    // 열 수 있는 앱이 없는 기기에서는 startActivity가 예외를 던짐
    runCatching {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    }
}
