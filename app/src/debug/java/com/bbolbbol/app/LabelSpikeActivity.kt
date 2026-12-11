package com.bbolbbol.app

import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.bbolbbol.app.ui.mission.CUSTOM_LABEL_CONFIDENCE
import com.bbolbbol.app.ui.mission.CustomLabelModel
import com.bbolbbol.app.ui.mission.DEFAULT_LABEL_CONFIDENCE
import com.bbolbbol.app.ui.mission.DefaultLabelModel
import com.bbolbbol.app.ui.mission.LabelModel
import com.bbolbbol.app.ui.mission.MissionLabel
import com.bbolbbol.app.ui.mission.MissionVerdict
import com.bbolbbol.app.ui.mission.PlaceMission
import com.bbolbbol.app.ui.mission.judge
import com.bbolbbol.app.ui.mission.judgeBoth
import com.bbolbbol.app.ui.mission.judged
import com.bbolbbol.app.ui.mission.missionsByCategory
import com.bbolbbol.app.ui.mission.usesCustomModel
import com.bbolbbol.app.ui.theme.BbolTheme
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * [시험] 사진 임무 인식 시험 화면. 디버그 빌드에만 있음 (앱 아이콘 없음. 여는 법은 app/src/debug/AndroidManifest.xml).
 * 사진을 찍거나 여러 장 고르면 사진마다
 *   - 기본 모델(ML Kit 번들)의 이름표 상위 몇 개와 뽈뽈 전용 모델의 분류별 확신도를 한 줄씩 나란히 보이고
 *   - 판정하는 임무마다 기본 모델만 본 판정, 전용 모델만 본 판정, 둘을 합친 판정(앱이 쓰는 것)을 보임
 * 앱이 쓰는 모델(DefaultLabelModel, CustomLabelModel)과 판정 규칙(judge, judgeBoth)을 그대로 부름. 모델이 실패하면 앱처럼 "판정 못 함".
 * 다만 사진은 원본 크기로 읽음 (앱은 올리려고 줄인 비트맵을 씀). 결과는 logcat(LabelSpike)에도 남김
 */
class LabelSpikeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { BbolTheme { Surface(Modifier.fillMaxSize()) { LabelSpikeScreen() } } }
    }
}

private const val TAG = "LabelSpike"

/** 기본 모델 이름표는 확신도가 높은 순으로 이만큼만 보임 (전용 모델은 분류가 5개라 모두 보임) */
private const val TOP_DEFAULT_LABELS = 5

/** 판정하는 임무 전부 (카페 음료·디저트, 공원, 도서관, 스터디카페, 문화유산, 박물관) */
private val JUDGED_MISSIONS: List<PlaceMission> = missionsByCategory.values.flatten().filter { it.judged }

/** 모델 하나를 돌린 결과. labels = 붙인 이름표(실패했으면 null), error = 실패한 까닭, millis = 걸린 시간 */
private class ModelRun(val labels: List<MissionLabel>?, val error: String?, val millis: Long) {
    /** 확신도가 높은 순으로 "Cup 0.72 · Coffee 0.65" */
    fun text(limit: Int, empty: String): String = when {
        labels == null -> "실패: $error"
        labels.isEmpty() -> empty
        else -> labels.sortedByDescending { it.confidence }.take(limit).joinToString(" · ") { "${it.text} ${"%.2f".format(it.confidence)}" }
    }
}

/**
 * 임무 하나의 판정.
 *   byDefault = 기본 모델만 봤을 때, byCustom = 전용 모델만 봤을 때(전용 모델을 안 쓰는 임무면 null), verdict = 둘을 합친 판정(앱이 쓰는 것)
 */
private class MissionLine(val mission: PlaceMission, val byDefault: MissionVerdict, val byCustom: MissionVerdict?, val verdict: MissionVerdict) {
    fun text(): String = "${mission.goal}: 기본 ${byDefault.word()} · 전용 ${byCustom?.word() ?: "안 씀"} → ${verdict.word()}"
}

private fun MissionVerdict.word(): String = when (this) {
    MissionVerdict.PASSED -> "통과"
    MissionVerdict.FAILED -> "불통과"
    MissionVerdict.UNKNOWN -> "판정 못 함"
}

/** 사진 한 장의 결과. error = 사진을 읽지 못한 까닭 (읽었으면 null) */
private class SpikeResult(val title: String, val default: ModelRun, val custom: ModelRun, val error: String? = null) {
    val missions: List<MissionLine> = JUDGED_MISSIONS.map { mission ->
        MissionLine(
            mission,
            byDefault = judge(default.labels.orEmpty(), mission, customLabels = null),
            byCustom = if (mission.usesCustomModel) judge(emptyList(), mission, custom.labels) else null,
            verdict = judgeBoth(default.labels, mission, mission.usesCustomModel) { custom.labels },
        )
    }

    val defaultText: String get() = default.text(TOP_DEFAULT_LABELS, "이름표 없음")
    val customText: String get() = custom.text(Int.MAX_VALUE, "분류 없음")
}

/** 모델 하나를 돌림. 실패해도(모델 파일 없음, 라이브러리를 못 불러옴) 화면에 까닭을 보이도록 예외를 결과로 바꿈 */
private suspend fun runModel(model: LabelModel, image: InputImage): ModelRun {
    val start = SystemClock.elapsedRealtime()
    val (labels, error) = try {
        model.label(image) to null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null to e.toString()
    } catch (e: LinkageError) {
        null to e.toString()
    }
    return ModelRun(labels, error, SystemClock.elapsedRealtime() - start)
}

@Composable
private fun LabelSpikeScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val results = remember { mutableStateListOf<SpikeResult>() }
    val count = remember { intArrayOf(0) }
    // 여러 장을 골라도 한 장씩 차례로 봄 (원본 크기 비트맵을 한꺼번에 여러 장 읽으면 메모리가 모자람)
    val oneAtATime = remember { Mutex() }

    fun label(uri: Uri, title: String) {
        scope.launch {
            val result = oneAtATime.withLock {
                val image = runCatching { withContext(Dispatchers.IO) { InputImage.fromFilePath(context, uri) } }.getOrElse {
                    val none = ModelRun(null, "사진 없음", 0)
                    return@withLock SpikeResult(title, none, none, error = it.toString())
                }
                // 앱처럼 두 모델을 같이 돌림
                coroutineScope {
                    val custom = async { runModel(CustomLabelModel, image) }
                    SpikeResult(title, runModel(DefaultLabelModel, image), custom.await())
                }
            }
            results.add(0, result)
            Log.i(TAG, "$title 기본(${result.default.millis}ms)=[${result.defaultText}] 전용(${result.custom.millis}ms)=[${result.customText}] " +
                "통과=${result.missions.filter { it.verdict == MissionVerdict.PASSED }.map { it.mission.code }}")
        }
    }

    val photoFile = remember { File(context.cacheDir, "photos/spike.jpg").apply { parentFile?.mkdirs() } }
    val photoUri = remember { FileProvider.getUriForFile(context, "${context.packageName}.files", photoFile) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        if (saved) label(photoUri, "카메라 ${++count[0]}")
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
        uris.forEach { label(it, "갤러리 ${++count[0]}") }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("[시험] 사진 임무 인식", style = MaterialTheme.typography.titleLarge)
        Text(
            "통과 기준: 기본 모델 이름표 $DEFAULT_LABEL_CONFIDENCE 이상, 전용 모델 분류 $CUSTOM_LABEL_CONFIDENCE 이상. 하나라도 통과면 통과",
            style = MaterialTheme.typography.bodySmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { camera.launch(photoUri) }) { Text("카메라로 찍기") }
            Button(onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("사진 고르기") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(results) { r ->
                Card {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(r.title, style = MaterialTheme.typography.titleSmall)
                        if (r.error != null) {
                            Text("사진을 읽지 못함: ${r.error}", color = MaterialTheme.colorScheme.error)
                        } else {
                            // 두 모델이 본 것을 한 줄씩 나란히
                            ModelLine("기본 모델", r.default.millis, r.defaultText, failed = r.default.labels == null)
                            ModelLine("전용 모델", r.custom.millis, r.customText, failed = r.custom.labels == null)
                            r.missions.forEach { line ->
                                Text(
                                    line.text(),
                                    style = MaterialTheme.typography.bodySmall,
                                    // 통과한 임무는 강조하고, 전용 모델 덕분에 통과한 임무는 굵게
                                    color = if (line.verdict == MissionVerdict.PASSED) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (line.verdict == MissionVerdict.PASSED && line.byDefault != MissionVerdict.PASSED) FontWeight.Bold else null,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 모델 한 줄: "기본 모델 120ms | Cup 0.72 · Coffee 0.65". 두 줄의 값이 같은 자리에서 시작하게 이름 칸의 폭을 맞춤 */
@Composable
private fun ModelLine(name: String, millis: Long, text: String, failed: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.width(64.dp)) {
            Text(name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Text("${millis}ms", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(text, style = MaterialTheme.typography.bodySmall, color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
    }
}
