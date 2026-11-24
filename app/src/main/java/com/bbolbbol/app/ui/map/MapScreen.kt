package com.bbolbbol.app.ui.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbolbbol.app.BuildConfig
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.Place
import com.bbolbbol.app.data.apiCall
import com.kakao.vectormap.KakaoMap
import com.kakao.vectormap.KakaoMapReadyCallback
import com.kakao.vectormap.LatLng
import com.kakao.vectormap.MapLifeCycleCallback
import com.kakao.vectormap.MapView
import com.kakao.vectormap.label.CompetitionType
import com.kakao.vectormap.label.LabelLayerOptions
import com.kakao.vectormap.label.LabelOptions
import com.kakao.vectormap.label.LabelStyle
import com.kakao.vectormap.label.LabelStyles
import com.kakao.vectormap.label.LabelTextBuilder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// 지도를 처음 열 때 보여줄 위치(경복궁). 위치 권한이 없을 때 둘러보기의 기준 위치로도 쓸 예정
private val JONGNO: LatLng = LatLng.from(37.5796, 126.9770)

// ponytail: 검색 반경 고정(서버 최대 5000). 지도를 많이 축소해서 쓰게 되면 화면에 보이는 범위로 계산하기
private const val SEARCH_RADIUS_M = 2000

data class MapUiState(
    val places: List<Place> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
)

class MapViewModel : ViewModel() {
    private val _ui = MutableStateFlow(MapUiState())
    val ui = _ui.asStateFlow()

    init {
        loadPlaces(JONGNO.latitude, JONGNO.longitude)
    }

    /** (lat, lng) 주변 장소를 불러옴. 처음 들어올 때와 [이 지역 재검색]을 누를 때 부름 */
    fun loadPlaces(lat: Double, lng: Double) {
        _ui.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            apiCall { Network.api.places(lat, lng, SEARCH_RADIUS_M) }
                .onSuccess { data -> _ui.update { it.copy(places = data.places) } }
                .onFailure { e -> _ui.update { it.copy(error = e.message) } }
            _ui.update { it.copy(loading = false) }
        }
    }
}

// TODO(강성준): 위치 권한(거부 시 종로구 둘러보기), 마커를 누르면 장소 상세 바텀시트, 도착 인증, 사진 업로드
@Composable
fun MapScreen(vm: MapViewModel = viewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val density = LocalDensity.current.density
    var map by remember { mutableStateOf<KakaoMap?>(null) }
    var mapError by remember { mutableStateOf<String?>(null) }

    // 지도가 준비됐을 때, 그리고 장소 목록이 바뀔 때마다 마커를 다시 그림
    LaunchedEffect(map, ui.places) {
        map?.let { showMarkers(it, ui.places, density) }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (BuildConfig.KAKAO_NATIVE_APP_KEY.isBlank()) {
            Text(
                "local.properties에 KAKAO_NATIVE_APP_KEY를 넣고 다시 실행해 주세요.",
                Modifier.padding(24.dp),
                textAlign = TextAlign.Center,
            )
            return@Box
        }

        KakaoMapView(Modifier.fillMaxSize(), onReady = { map = it }, onError = { mapError = it })

        Column(
            Modifier.align(Alignment.TopCenter).padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ElevatedButton(
                onClick = {
                    // 지금 보고 있는 지도 한가운데를 기준으로 다시 검색
                    map?.cameraPosition?.position?.let { vm.loadPlaces(it.latitude, it.longitude) }
                },
                enabled = map != null && !ui.loading,
            ) {
                Text(if (ui.loading) "불러오는 중..." else "이 지역 재검색")
            }
            (mapError?.let { "지도를 불러오지 못했어요. ($it)" } ?: ui.error)?.let { message ->
                Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.small) {
                    Text(message, Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                }
            }
        }
    }
}

/** 지도 위 마커를 지금 장소 목록으로 바꿈. 주황 = 뽈뽈 추천, 회색 = 오늘 인증 완료, 초록 = 그 밖의 장소 */
private fun showMarkers(map: KakaoMap, places: List<Place>, density: Float) {
    val manager = map.labelManager ?: return
    // 전용 레이어를 한 번만 만듦. Lower = 우리 마커와 겹치는 카카오 기본 장소 이름을 숨김
    val layer = manager.getLayer("places")
        ?: manager.addLayer(LabelLayerOptions.from("places").setCompetitionType(CompetitionType.Lower))
        ?: return
    layer.removeAll()
    places.forEach { place ->
        val style = when {
            place.isCompleted -> markerStyle(map, "completed", 0xFF9AA0A6.toInt(), density)
            place.isHot -> markerStyle(map, "hot", 0xFFF2711C.toInt(), density)
            else -> markerStyle(map, "normal", 0xFF1B7461.toInt(), density)
        }
        layer.addLabel(
            LabelOptions.from(LatLng.from(place.lat, place.lng))
                .setStyles(style)
                .setTexts(LabelTextBuilder().setTexts(place.name)),
        )
    }
}

/** 색깔 동그라미 + 장소 이름 스타일. 같은 id로는 한 번만 만들고 다시 씀 */
private fun markerStyle(map: KakaoMap, id: String, color: Int, density: Float): LabelStyles? {
    val manager = map.labelManager ?: return null
    return manager.getLabelStyles(id) ?: manager.addLabelStyles(
        LabelStyles.from(
            id,
            LabelStyle.from(dotBitmap(color, density))
                .setApplyDpScale(false) // 크기를 아래에서 직접 화면 밀도에 맞췄음
                .setTextStyles((12 * density).toInt(), 0xFF202124.toInt(), (2 * density).toInt(), Color.WHITE),
        ),
    )
}

private fun dotBitmap(color: Int, density: Float): Bitmap {
    val size = (22 * density).toInt()
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val center = size / 2f
    paint.color = Color.WHITE
    canvas.drawCircle(center, center, center, paint)
    paint.color = color
    canvas.drawCircle(center, center, center - 3 * density, paint)
    return bitmap
}

/** 카카오맵은 Compose용이 없어서, 기존 View인 MapView를 AndroidView로 감싸서 씀 */
@Composable
private fun KakaoMapView(modifier: Modifier, onReady: (KakaoMap) -> Unit, onError: (String) -> Unit) {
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
                        override fun onMapReady(map: KakaoMap) = onReady(map)

                        override fun getPosition(): LatLng = JONGNO

                        override fun getZoomLevel(): Int = 15
                    },
                )
            }
        },
    )
}
