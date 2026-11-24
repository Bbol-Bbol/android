package com.bbolbbol.app.ui.map

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bbolbbol.app.BuildConfig
import com.kakao.vectormap.KakaoMap
import com.kakao.vectormap.KakaoMapReadyCallback
import com.kakao.vectormap.LatLng
import com.kakao.vectormap.MapLifeCycleCallback
import com.kakao.vectormap.MapView

// 지도를 처음 열 때 보여줄 위치(경복궁). 위치 권한이 없을 때 둘러보기의 기준 위치로도 쓸 예정
private val JONGNO: LatLng = LatLng.from(37.5796, 126.9770)

// TODO(강성준): 주변 장소 마커, 위치 권한(거부 시 종로구 둘러보기), 장소 상세 바텀시트, 도착 인증, 사진 업로드
@Composable
fun MapScreen() {
    var error by remember { mutableStateOf<String?>(null) }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (BuildConfig.KAKAO_NATIVE_APP_KEY.isBlank()) {
            Text(
                "local.properties에 KAKAO_NATIVE_APP_KEY를 넣고 다시 실행해 주세요.",
                Modifier.padding(24.dp),
                textAlign = TextAlign.Center,
            )
        } else {
            KakaoMapView(Modifier.fillMaxSize(), onError = { error = it })
            error?.let {
                Text("지도를 불러오지 못했어요.\n$it", Modifier.padding(24.dp), textAlign = TextAlign.Center)
            }
        }
    }
}

/** 카카오맵은 Compose용이 없어서, 기존 View인 MapView를 AndroidView로 감싸서 씀 */
@Composable
private fun KakaoMapView(modifier: Modifier, onError: (String) -> Unit) {
    val context = LocalContext.current
    val mapView = remember { MapView(context) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    // 화면이 보이는 동안만 지도를 돌리고, 화면을 떠나면 정리함 (카카오맵 SDK가 직접 불러 달라고 요구하는 부분)
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.resume()
                Lifecycle.Event.ON_PAUSE -> mapView.pause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            mapView.finish()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = {
            mapView.apply {
                start(
                    object : MapLifeCycleCallback() {
                        override fun onMapDestroy() {}

                        // 앱 키나 키 해시가 디벨로퍼스에 등록된 값과 다르면 여기로 옴 (401)
                        override fun onMapError(e: Exception) = onError(e.message ?: "알 수 없는 오류")
                    },
                    object : KakaoMapReadyCallback() {
                        override fun onMapReady(map: KakaoMap) {}

                        override fun getPosition(): LatLng = JONGNO

                        override fun getZoomLevel(): Int = 15
                    },
                )
            }
        },
    )
}
