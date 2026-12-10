package com.bbolbbol.app.ui.share

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.bbolbbol.app.R
import com.bbolbbol.app.ui.map.sampleSizeFor
import com.bbolbbol.app.ui.mypage.SubPageLayout
import com.bbolbbol.app.ui.mypage.formatPointGain
import com.bbolbbol.app.ui.theme.BbolSky
import com.bbolbbol.app.ui.theme.Jua
import com.bbolbbol.app.ui.theme.PawIcon
import com.bbolbbol.app.ui.theme.PillTabs
import com.bbolbbol.app.ui.theme.Pretendard
import com.bbolbbol.app.ui.theme.categoryColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import kotlin.math.min
import kotlin.math.roundToInt

// ======================================================================
// 인증 카드 공유 ("구름 티켓")
//   ShareCardData   : 카드에 들어갈 내용
//   ShareCard       : 카드 그림. 스토리(9:16)와 정사각형(1:1)
//   ShareCardDialog : 미리보기 + 모양 고르기 + [공유하기] / [갤러리에 저장]
//
// 카드는 Compose로 그린 화면을 그대로 그림 파일로 떠냄 (rememberGraphicsLayer → toImageBitmap).
// 그래서 미리보기와 저장되는 그림이 항상 같음. 서버는 안 건드림.
// 카드에는 장소 이름만 넣고 좌표·주소는 넣지 않음
//   쓰는 곳: 지도의 장소 시트(방금 인증한 곳, MapScreen.kt), 활동 일지(ActivityLogScreen.kt)
// ======================================================================

/** 카드에 들어갈 내용. 사진이 없으면(photo = null) 카테고리 색 바탕의 기본 카드 */
data class ShareCardData(
    val placeName: String,
    val category: String, // 카테고리 코드 (색을 정함)
    val categoryName: String, // 화면용 이름 (예: 유적지)
    val date: String, // "12월 6일" (shareCardDate). 비어 있으면 안 그림
    val point: Int, // 이 방문으로 받은 점수 합계 (사진 보너스와 임무 보너스 포함)
    val photo: Bitmap?,
)

/** 인증 시각 "2026-12-06T14:20:00" → "12월 6일". 날짜를 못 읽으면 빈 글자 (카드에서 날짜만 빠짐) */
internal fun shareCardDate(isoDateTime: String): String =
    runCatching { LocalDate.parse(isoDateTime.substringBefore('T')) }.getOrNull()?.let(::shareCardDate).orEmpty()

internal fun shareCardDate(date: LocalDate): String = "${date.monthValue}월 ${date.dayOfMonth}일"

/** 카드에 넣을 사진의 긴 변(px). 사진 칸이 816x900px라 이 정도면 충분하고, 원본(수 MB)을 그대로 읽으면 메모리가 모자랄 수 있음 */
internal const val SHARE_PHOTO_PX = 1600

/** 방금 찍은 인증 사진 파일을 카드용 크기로 읽음. 못 읽으면 null → 사진 없는 카드로 그림 */
internal fun loadCardPhoto(file: File): Bitmap? = runCatching {
    if (Build.VERSION.SDK_INT >= 28) {
        // ImageDecoder는 사진에 적힌 회전 정보(EXIF)를 반영해서 읽어 줌 → 세로로 찍은 사진이 눕지 않음
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            decoder.setTargetSampleSize(sampleSizeFor(maxOf(info.size.width, info.size.height), SHARE_PHOTO_PX))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE // 하드웨어 비트맵은 그림으로 떠낼 때 못 그리는 기기가 있음
        }
    } else {
        // ponytail: Android 8(API 26, 27)은 4분의 1로만 줄이고 회전 정보를 안 읽어서 세로 사진이 누울 수 있음. 필요하면 ExifInterface 추가
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = 4 })
    }
}.getOrNull()

// ---------------------------------------------------------------- 카드 그림

/** 카드 너비(dp). 밀도 3으로 그려서 가로 1080px이 됨 (인스타 스토리 1080x1920, 피드 1080x1080) */
private const val CARD_WIDTH = 360
private val CardDensity = Density(density = 3f, fontScale = 1f)

/** 카드 모양별 치수(dp, 글자는 sp). 배치는 같고 크기만 다름 */
private class CardSpec(
    val height: Int, // 카드 높이
    val ticketTop: Int, // 카드 위에서 티켓까지
    val ticketWidth: Int,
    val radius: Int, // 티켓 모서리. 사진 모서리는 이보다 8 작음
    val pad: Int, // 티켓 안쪽 여백
    val photoHeight: Int,
    val name: Int, // 장소 이름 글자 크기
    val nameTop: Int, // 사진과 이름 사이
    val metaTop: Int, // 이름과 카테고리 줄 사이
    val metaBottom: Int, // 카테고리 줄과 절취선 사이
    val stubSide: Int, // 절취선 아래 칸의 좌우 여백
    val stubTop: Int,
    val stubBottom: Int,
    val wordmark: Int, // "뽈뽈 입장권" 글자 크기
    val point: Int, // 점수 글자 크기
    val stamp: Int, // 도장 지름
    val stampTop: Int, // 티켓 위에서 도장까지
    val mascot: Int, // 사진 없는 카드의 마스코트 지름
)

private val Story = CardSpec(
    height = 640, ticketTop = 84, ticketWidth = 296, radius = 24, pad = 12, photoHeight = 300,
    name = 30, nameTop = 14, metaTop = 6, metaBottom = 16, stubSide = 22, stubTop = 14, stubBottom = 16,
    wordmark = 19, point = 15, stamp = 92, stampTop = 262, mascot = 150,
)
private val Square = CardSpec(
    height = 360, ticketTop = 34, ticketWidth = 252, radius = 20, pad = 10, photoHeight = 150,
    name = 22, nameTop = 10, metaTop = 4, metaBottom = 12, stubSide = 16, stubTop = 10, stubBottom = 12,
    wordmark = 16, point = 13, stamp = 76, stampTop = 118, mascot = 96,
)

/** 카드 안 작은 글자 (Pretendard). 줄높이를 안 정해서 글자 크기에 맞는 기본 줄높이로 그림 */
private fun label(size: Float, weight: FontWeight, color: Color) =
    TextStyle(fontFamily = Pretendard, fontSize = size.sp, fontWeight = weight, color = color)

/**
 * 카드 그림. 크기는 360dp x 640dp(스토리) 또는 360dp x 360dp(정사각형)로 고정.
 * 화면에 맞추는 일과 그림으로 떠내는 일은 CardPreview가 함
 */
@Composable
fun ShareCard(data: ShareCardData, square: Boolean, modifier: Modifier = Modifier) {
    val s = if (square) Square else Story
    Box(modifier.size(CARD_WIDTH.dp, s.height.dp).clipToBounds().background(BbolSky)) {
        // 구름: 티켓 양옆의 반원 홈과 겹치지 않는 자리에 둠 (홈이 하늘색이라 구름 위에 놓이면 티가 남)
        if (square) {
            Cloud(Modifier.offset((-58).dp, 22.dp).alpha(0.9f))
            Cloud(Modifier.align(Alignment.BottomEnd).offset(64.dp, 18.dp).alpha(0.8f))
        } else {
            Cloud(Modifier.offset((-34).dp, 18.dp).alpha(0.9f))
            Cloud(Modifier.align(Alignment.TopEnd).offset(52.dp, 200.dp).alpha(0.8f))
            Cloud(Modifier.align(Alignment.BottomStart).offset((-44).dp, (-28).dp).alpha(0.8f))
        }
        Ticket(data, s, Modifier.align(Alignment.TopCenter).padding(top = s.ticketTop.dp))
        if (!square) {
            // 시작 화면(StartScreen.kt)의 소개 문구와 같은 글자
            Text(
                "매일 가던 길이 퀘스트가 돼요",
                Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp),
                style = TextStyle(fontFamily = Jua, fontSize = 15.sp, color = MaterialTheme.colorScheme.onPrimaryContainer),
            )
        }
    }
}

/** 흰 구름: 긴 알약 하나 위에 동그라미 둘 */
@Composable
private fun Cloud(modifier: Modifier = Modifier) {
    val white = MaterialTheme.colorScheme.surface
    Canvas(modifier.size(150.dp, 66.dp)) {
        drawRoundRect(white, Offset(0f, 26.dp.toPx()), Size(150.dp.toPx(), 40.dp.toPx()), CornerRadius(20.dp.toPx()))
        drawOval(white, Offset(26.dp.toPx(), 0f), Size(56.dp.toPx(), 54.dp.toPx()))
        drawOval(white, Offset(70.dp.toPx(), 12.dp.toPx()), Size(44.dp.toPx(), 40.dp.toPx()))
    }
}

/** 흰 티켓: 사진, 장소 이름, 카테고리·날짜, 절취선, "뽈뽈 입장권"과 점수. 사진 모서리에 도장 */
@Composable
private fun Ticket(data: ShareCardData, s: CardSpec, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val category = categoryColor(data.category)
    Box(modifier.width(s.ticketWidth.dp)) {
        Column(
            Modifier
                // 그림자: 높이 그림자(Modifier.shadow)는 그림으로 떠낼 때 안 찍혀서, 티켓보다 조금 큰 옅은 네모를 뒤에 직접 그림
                .drawBehind {
                    val grow = 3.dp.toPx()
                    drawRoundRect(
                        colors.onSurface.copy(alpha = 0.09f),
                        topLeft = Offset(-grow, -grow / 3),
                        size = Size(size.width + grow * 2, size.height + grow * 3),
                        cornerRadius = CornerRadius((s.radius + 3).dp.toPx()),
                    )
                }
                .background(colors.surface, RoundedCornerShape(s.radius.dp)),
        ) {
            Column(Modifier.padding(start = s.pad.dp, top = s.pad.dp, end = s.pad.dp)) {
                val photoModifier = Modifier.fillMaxWidth().height(s.photoHeight.dp).clip(RoundedCornerShape((s.radius - 8).dp))
                if (data.photo != null) {
                    Image(data.photo.asImageBitmap(), contentDescription = "인증 사진", photoModifier, contentScale = ContentScale.Crop)
                } else {
                    NoPhoto(category, s.mascot.dp, photoModifier)
                }
                Column(Modifier.padding(start = (s.pad - 2).dp, top = s.nameTop.dp, end = (s.pad - 2).dp, bottom = s.metaBottom.dp)) {
                    // 이름 오른쪽은 도장이 덮으니 그만큼 비워 두고, 긴 이름은 글자를 줄여서 한 줄에 맞춤
                    Box(Modifier.height((s.name + 6).dp).padding(end = (s.stamp - 24).dp), contentAlignment = Alignment.CenterStart) {
                        BasicText(
                            data.placeName,
                            style = TextStyle(fontFamily = Jua, fontSize = s.name.sp, color = colors.onSurface),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = s.name.sp),
                        )
                    }
                    Row(
                        Modifier.padding(top = s.metaTop.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 카테고리: 장소 아이콘(PlaceIcon)과 같은 방식 = 카테고리 색을 연하게 깔고 같은 색 발바닥
                        Row(
                            Modifier.background(category.copy(alpha = 0.18f), CircleShape).padding(start = 8.dp, top = 3.dp, end = 10.dp, bottom = 3.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(PawIcon, contentDescription = null, Modifier.size(13.dp), tint = category)
                            Text(data.categoryName, style = label(12f, FontWeight.SemiBold, colors.onSurface))
                        }
                        if (data.date.isNotEmpty()) Text(data.date, style = label(13f, FontWeight.Medium, colors.onSurfaceVariant))
                    }
                }
            }
            // 절취선: 점선 + 양쪽 끝의 반원 홈 (바탕색 동그라미를 티켓 가장자리에 걸쳐 그려서 티켓과 그림자를 같이 파냄)
            Canvas(Modifier.fillMaxWidth().height(2.dp)) {
                val y = size.height / 2
                drawLine(
                    colors.outlineVariant, Offset(20.dp.toPx(), y), Offset(size.width - 20.dp.toPx(), y),
                    strokeWidth = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())),
                )
                drawCircle(BbolSky, 12.dp.toPx(), Offset(0f, y))
                drawCircle(BbolSky, 12.dp.toPx(), Offset(size.width, y))
            }
            Row(
                Modifier.fillMaxWidth().padding(start = s.stubSide.dp, top = s.stubTop.dp, end = s.stubSide.dp, bottom = s.stubBottom.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(PawIcon, contentDescription = null, Modifier.size((s.wordmark - 1).dp), tint = colors.primary)
                Spacer(Modifier.width(6.dp))
                Text("뽈뽈 입장권", style = TextStyle(fontFamily = Jua, fontSize = s.wordmark.sp, color = colors.primary))
                Spacer(Modifier.weight(1f))
                Text(
                    formatPointGain(data.point), // "+350점"
                    Modifier.background(colors.tertiaryContainer, CircleShape).padding(horizontal = 14.dp, vertical = 5.dp),
                    style = label(s.point.toFloat(), FontWeight.Bold, colors.onTertiaryContainer),
                )
            }
        }
        // 도장은 티켓 밖으로 14dp 삐져나오게
        Stamp(s.stamp.dp, Modifier.align(Alignment.TopEnd).offset(14.dp, s.stampTop.dp).rotate(-12f))
    }
}

/** 발바닥 도장. 어떤 사진 위에서도 읽히게 흰 원판 위에 보라색으로 찍음 */
@Composable
private fun Stamp(size: Dp, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.primary
    Box(
        modifier.size(size).background(MaterialTheme.colorScheme.surface, CircleShape).border(3.dp, ink, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.size(size - 16.dp).border(1.dp, ink, CircleShape),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 크기는 짝수 dp로: 가운데에 놓을 때 반 픽셀에 걸리면 아이콘 가장자리에 옅은 줄이 찍힘
            Icon(PawIcon, contentDescription = null, Modifier.size(((size.value * 0.33f / 2).roundToInt() * 2).dp), tint = ink)
            Text("도착 인증", style = label(size.value * 0.105f, FontWeight.Bold, ink).copy(letterSpacing = 1.sp))
            Text("BBOLBBOL", style = label(size.value * 0.075f, FontWeight.Bold, ink).copy(letterSpacing = 1.sp))
        }
    }
}

/** 사진 없이 인증한 곳의 그림: 카테고리 색을 연하게 깐 바탕 + 같은 색 발바닥 무늬 + 마스코트(앱 아이콘 그림) */
@Composable
private fun NoPhoto(category: Color, mascot: Dp, modifier: Modifier = Modifier) {
    val tint = category.copy(alpha = 0.3f)
    Box(modifier.background(category.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        Icon(PawIcon, contentDescription = null, Modifier.align(Alignment.TopStart).offset((-14).dp, 18.dp).rotate(-22f).size(86.dp), tint = tint)
        Icon(PawIcon, contentDescription = null, Modifier.align(Alignment.TopEnd).offset((-10).dp, (-8).dp).rotate(18f).size(64.dp), tint = tint)
        Icon(PawIcon, contentDescription = null, Modifier.align(Alignment.BottomEnd).offset(12.dp, (-14).dp).rotate(-12f).size(74.dp), tint = tint)
        Icon(PawIcon, contentDescription = null, Modifier.align(Alignment.BottomStart).offset(22.dp, 6.dp).rotate(26f).size(52.dp), tint = tint)
        Image(
            painterResource(R.mipmap.ic_launcher_0_foreground),
            contentDescription = null,
            Modifier.size(mascot).clip(CircleShape).border(5.dp, MaterialTheme.colorScheme.surface, CircleShape),
            contentScale = ContentScale.Crop,
        )
    }
}

// ---------------------------------------------------------------- 공유 화면

/**
 * 카드를 저장할 크기(가로 1080px) 그대로 그리고, 화면에는 주어진 칸에 맞게 줄여서 보여 줌.
 * layer에는 줄이기 전의 그림이 담김 → ShareCardDialog가 거기서 그림 파일을 떠냄
 */
@Composable
private fun CardPreview(data: ShareCardData, square: Boolean, layer: GraphicsLayer, modifier: Modifier = Modifier) {
    // 밀도를 3으로 고정: 기기 화면 밀도나 글자 크기 설정과 상관없이 항상 같은 그림이 나옴
    CompositionLocalProvider(LocalDensity provides CardDensity) {
        Box(
            modifier
                .layout { measurable, constraints ->
                    val card = measurable.measure(Constraints()) // 카드가 정한 크기 그대로 (1080 x 1920 또는 1080 x 1080)
                    val scale = min(constraints.maxWidth / card.width.toFloat(), constraints.maxHeight / card.height.toFloat())
                    layout((card.width * scale).roundToInt(), (card.height * scale).roundToInt()) {
                        card.placeWithLayer(0, 0) {
                            scaleX = scale
                            scaleY = scale
                            transformOrigin = TransformOrigin(0f, 0f)
                        }
                    }
                }
                .drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                },
        ) { ShareCard(data, square) }
    }
}

/**
 * 카드 공유 창 (화면 전체). 뒤로가기나 왼쪽 위 화살표 → onDismiss
 * data가 null이면 준비 중(사진 받는 중)이라 동그라미만 보이고 버튼은 꺼짐
 */
@Composable
fun ShareCardDialog(data: ShareCardData?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer() // 카드 그림이 담기는 곳
    var square by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) } // 그림을 떠서 저장하는 중 (버튼 잠금)

    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    /** 카드를 그림으로 떠서 work(파일 쓰기, IO 스레드)에 넘기고, 끝나면 결과를 done에 넘김. 실패하면 null */
    fun <T> export(work: (Bitmap) -> T, done: (T?) -> Unit) {
        busy = true
        scope.launch {
            val result = runCatching {
                val image = layer.toImageBitmap().asAndroidBitmap()
                // 하드웨어 비트맵은 파일로 못 쓰는 기기가 있어서 보통 비트맵으로 복사
                val bitmap = if (image.config == Bitmap.Config.HARDWARE) image.copy(Bitmap.Config.ARGB_8888, false) else image
                withContext(Dispatchers.IO) { work(bitmap) }
            }.getOrNull()
            busy = false
            done(result)
        }
    }

    // usePlatformDefaultWidth = false: 기본 다이얼로그 폭 제한을 풀어서 화면 전체를 씀
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            SubPageLayout(title = "카드로 공유", onBack = onDismiss) {
                Column(
                    Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        if (data == null) {
                            CircularProgressIndicator()
                        } else {
                            Box(Modifier.shadow(8.dp, MaterialTheme.shapes.small)) { CardPreview(data, square, layer) }
                        }
                    }
                    PillTabs(
                        labels = listOf("스토리", "정사각형"),
                        selected = if (square) 1 else 0,
                        strong = true,
                        modifier = Modifier.fillMaxWidth(),
                        onSelect = { square = it == 1 },
                    )
                    Text(
                        "카드에 장소 이름이 들어가요. 집 근처라면 올리기 전에 한 번 더 확인해 주세요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = {
                            export({ saveForShare(context, it) }) { uri ->
                                if (uri != null) shareImage(context, uri) else toast("카드를 만들지 못했어요.")
                            }
                        },
                        enabled = data != null && !busy,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text("공유하기") }
                    // 갤러리 저장은 권한 없이 되는 Android 10부터. 그 아래 버전은 [공유하기]로 보낼 수 있음
                    if (Build.VERSION.SDK_INT >= 29) {
                        OutlinedButton(
                            onClick = {
                                export({ saveToGallery(context, it) }) { ok ->
                                    toast(if (ok == true) "갤러리에 저장했어요." else "저장하지 못했어요.")
                                }
                            },
                            enabled = data != null && !busy,
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                        ) { Text("갤러리에 저장") }
                    }
                }
            }
        }
    }
}

/**
 * 카드 그림을 앱 캐시(photos/)에 JPEG로 쓰고, 다른 앱에 넘길 주소(content://)를 돌려줌.
 * FileProvider와 photos/ 폴더는 인증 사진용으로 이미 열려 있음 (AndroidManifest.xml, res/xml/file_paths.xml)
 */
private fun saveForShare(context: Context, bitmap: Bitmap): Uri {
    val file = File(context.cacheDir, "photos/share-card.jpg").apply { parentFile?.mkdirs() }
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
    return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
}

/** 안드로이드 공유 창을 엶 (인스타그램, 카카오톡 등). 공유할 수 있는 앱이 없으면 아무 일도 안 함 */
private fun shareImage(context: Context, uri: Uri) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/jpeg"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(null, uri) // 공유 창의 미리보기와 받는 앱이 그림을 읽을 수 있게
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "카드 공유")) }
}

/** 갤러리의 Pictures/BbolBbol 폴더에 저장. 성공하면 true */
@RequiresApi(29)
private fun saveToGallery(context: Context, bitmap: Bitmap): Boolean = runCatching {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "bbolbbol_${System.currentTimeMillis()}.jpg")
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/BbolBbol")
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) } ?: false
}.getOrDefault(false)
