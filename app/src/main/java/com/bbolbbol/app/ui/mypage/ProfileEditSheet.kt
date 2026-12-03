package com.bbolbbol.app.ui.mypage

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.ui.map.sampleSizeFor
import com.bbolbbol.app.ui.theme.PawAvatar
import com.bbolbbol.app.ui.theme.ProfileColorCodes
import com.bbolbbol.app.ui.theme.normalizeProfileColor
import com.bbolbbol.app.ui.theme.profileColorOf
import java.io.ByteArrayOutputStream

// =====================================================================================
// 마이페이지 "프로필 꾸미기"
//
// 프로필 동그라미(카메라 표시)를 누르면 아래에서 바텀시트가 올라옴 (MyPageScreen.kt의 ModalBottomSheet).
//   ┌──────────────────────────────┐
//   │ 프로필 꾸미기                  │
//   │          (미리보기)            │
//   │ 바탕색                        │
//   │  ●  ●  ●  ●                  │  ← 고른 색은 보라(primary) 테두리 + 체크
//   │  ●  ●  ●  ●                  │
//   │ [앨범에서 사진 고르기] [사진 지우기] │  ← 사진 지우기는 사진이 있을 때만
//   │ (저장 중 / 실패 / 성공 한 줄)    │
//   └──────────────────────────────┘
// 고르는 즉시 저장함 (저장 버튼 없음). 실제 저장은 MyPageViewModel(MyPageScreen.kt)이 함.
//
// 쓰는 API (ApiService.kt):
//   PATCH  /users/me/profile        {"profileColor":"#DCEAFF"}  바탕색
//   POST   /users/me/profile-image  multipart photo (JPEG)       사진 올리기(있으면 바꿈) → 새 profileImageUrl
//   DELETE /users/me/profile-image                               사진 지우기
//   GET    /users/me                profileColor, profileImageUrl (마이 탭에 들어올 때)
//
// 발바닥 그림(ui/theme/Paw.kt의 PawAvatar)은 그대로 쓰고 동그라미 바탕색만 사용자 색으로 칠함.
// 랭킹·지도의 발바닥은 바뀌지 않음 (랭킹 응답에 색이 없음)
// =====================================================================================

/** 사진을 올리기 전에 줄이는 긴 변 px. 서버가 512px로 다시 줄이고 EXIF도 지움 → 그보다 넉넉하게만 */
internal const val PROFILE_UPLOAD_MAX_SIDE = 1024

/** 올릴 JPEG 품질 (지도 화면 인증 사진과 같음) */
private const val PROFILE_JPEG_QUALITY = 85

/** 사진 파일을 읽지 못했을 때(지원하지 않는 형식, 지워진 파일 등) 문구 */
internal const val PROFILE_PHOTO_READ_FAIL = "사진을 읽을 수 없어요. 다른 사진을 골라 주세요."

/** ProfileColorCodes와 같은 순서의 색 이름. 화면 읽기(TalkBack)용. 개수가 같은지는 ProfileEditTest가 확인함 */
internal val PROFILE_COLOR_NAMES = listOf("연하늘", "연노랑", "연분홍", "연초록", "연보라", "살구", "민트", "연자주")

/** 바텀시트의 색 동그라미 지름 (손가락으로 누르기 좋은 48dp) */
private val SWATCH_SIZE = 48.dp

/** 바텀시트 맨 위 미리보기 동그라미 지름 */
private val PREVIEW_SIZE = 80.dp

// ---------------- 실패 문구, 상태 바꾸기 (순수 함수라 단위 테스트함: ProfileEditTest) ----------------

/**
 * 프로필 저장 실패 → 화면 문구. 사진 관련 에러 코드만 우리 말로 바꾸고 나머지는 apiCall 문구 그대로
 * (SettingScreen.kt의 nicknameErrorMessage와 같은 방식):
 *   FILE413  10MB 초과
 *   FILE4001 그림이 아니거나 너무 큼(1600만 화소, 한 변 16384px 초과)
 *   FILE503  서버가 사진을 동시에 많이 처리하는 중 → 잠시 뒤 다시
 * 그 밖(네트워크, COMMON400, USER404 등)은 apiCall이 만든 문구("인터넷 연결을 확인해 주세요." 또는 서버 message)
 */
internal fun profileErrorMessage(e: Throwable): String = when ((e as? ApiException)?.code) {
    "FILE413" -> "사진 용량이 너무 커요."
    "FILE4001" -> "사진을 읽을 수 없어요. 다른 사진을 골라 주세요."
    "FILE503" -> "지금 사진을 처리하는 사람이 많아요. 잠시 뒤 다시 시도해 주세요."
    else -> e.message ?: "잠시 후 다시 시도해 주세요."
}

/** 저장을 시작함: 버튼을 막고 이전 알림·에러를 지움 */
internal fun MyPageUiState.profileSaveStarted(): MyPageUiState =
    copy(profileSaving = true, profileError = null, profileNotice = null)

/**
 * 바탕색 저장이 끝남. 고른 색은 누르자마자(저장 전에) 먼저 보여 줬으므로
 *   성공: 서버가 저장한 값(대문자)으로 맞춤
 *   실패: 누르기 전 색(previous)으로 되돌리고 실패 문구
 */
internal fun MyPageUiState.colorSaveFinished(previous: String?, result: Result<String>): MyPageUiState = result.fold(
    onSuccess = { saved -> copy(profileSaving = false, profileColor = saved) },
    onFailure = { e -> copy(profileSaving = false, profileColor = previous, profileError = profileErrorMessage(e)) },
)

/**
 * 사진 올리기·지우기가 끝남.
 *   성공: 새 사진 주소(지우기면 null)로 바꾸고 짧은 안내(successNotice)
 *   실패: 사진은 그대로 두고 실패 문구
 */
internal fun MyPageUiState.imageSaveFinished(result: Result<String?>, successNotice: String): MyPageUiState = result.fold(
    onSuccess = { url -> copy(profileSaving = false, profileImageUrl = url, profileNotice = successNotice) },
    onFailure = { e -> copy(profileSaving = false, profileError = profileErrorMessage(e)) },
)

// ---------------- 아바타 ----------------

/**
 * 프로필 동그라미. 사진이 있으면 동그랗게 자른 사진, 없거나 받는 중·실패면 색 동그라미 안의 발바닥(PawAvatar).
 *   colorCode: GET /users/me의 profileColor ("#DCEAFF", null이면 기본색)
 *   imageUrl : GET /users/me의 profileImageUrl ("/files/profiles/..", null이면 사진 없음)
 * 사진은 활동 일지와 같은 PhotoLoader(ActivityLogScreen.kt)로 받음: 토큰을 붙여 받고 메모리에 보관.
 * 새로 올리면 주소가 바뀌어서 예전 사진이 캐시에서 다시 나오는 일은 없음
 */
@Composable
internal fun ProfileAvatar(colorCode: String?, imageUrl: String?, size: Dp, modifier: Modifier = Modifier) {
    val color = profileColorOf(colorCode)
    if (imageUrl == null) {
        PawAvatar(color, size, modifier)
        return
    }
    // 동그라미 크기(px)만큼만 줄여 읽음
    val px = with(LocalDensity.current) { size.roundToPx() }
    // 주소가 바뀌면 다시 받음. 받는 동안은 바로 전 그림(처음이면 null → 발바닥)을 그대로 보여 줘서 깜빡이지 않음
    val bitmap by produceState<Bitmap?>(null, imageUrl, px) { value = PhotoLoader.load(imageUrl, px) }
    val loaded = bitmap
    if (loaded == null) {
        PawAvatar(color, size, modifier)
    } else {
        Image(
            bitmap = loaded.asImageBitmap(),
            contentDescription = "프로필 사진",
            contentScale = ContentScale.Crop, // 가운데를 기준으로 동그라미를 꽉 채움
            modifier = modifier.size(size).clip(CircleShape).background(color, CircleShape),
        )
    }
}

/** 카메라 모양 (24x24 기준 path, Material 아이콘 photo_camera). 기본 아이콘 묶음(core)에 카메라가 없어서 직접 그림 */
private val CameraIcon: ImageVector = ImageVector.Builder("Camera", 24.dp, 24.dp, 24f, 24f)
    .addPath(
        PathParser().parsePathString(
            "M12 8.8a3.2 3.2 0 1 0 0 6.4a3.2 3.2 0 1 0 0 -6.4z" + // 렌즈
                "M9 2L7.17 4H4c-1.1 0 -2 0.9 -2 2v12c0 1.1 0.9 2 2 2h16c1.1 0 2 -0.9 2 -2V6c0 -1.1 -0.9 -2 -2 -2h-3.17L15 2H9z" + // 몸통
                "M12 17c-2.76 0 -5 -2.24 -5 -5s2.24 -5 5 -5s5 2.24 5 5s-2.24 5 -5 5z", // 렌즈 테두리(구멍)
        ).toNodes(),
        fill = SolidColor(Color.Black),
    )
    .build()

/**
 * 마이페이지 머리의 프로필 동그라미 + 오른쪽 아래 작은 보라 카메라 표시.
 * 동그라미나 카메라 표시를 누르면 onClick → "프로필 꾸미기" 바텀시트.
 * 화면 읽기에는 "프로필 꾸미기" 버튼 하나로 읽힘 (카메라 표시는 따로 읽지 않음)
 */
@Composable
internal fun EditableProfileAvatar(colorCode: String?, imageUrl: String?, size: Dp, onClick: () -> Unit) {
    val badgeSize = size * 0.32f
    Box(Modifier.size(size)) {
        ProfileAvatar(
            colorCode,
            imageUrl,
            size,
            // clip → clickable 순서: 누를 때 물결이 동그라미 안에서만 보임
            modifier = Modifier
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .clearAndSetSemantics { contentDescription = "프로필 꾸미기" },
        )
        // 카메라 표시: 보라 동그라미 + 흰 카메라. 바탕색 테두리를 둘러서 프로필 동그라미와 떨어져 보이게 함
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .size(badgeSize)
                .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                // 따로 clickable을 두지 않음: 이 표시를 눌러도 아래 동그라미의 clickable이 받음.
                // 화면 읽기에서는 "프로필 꾸미기" 버튼 하나로만 읽히게 이 표시는 숨김
                .clearAndSetSemantics { },
            contentAlignment = Alignment.Center,
        ) {
            Icon(CameraIcon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(badgeSize * 0.55f))
        }
    }
}

// ---------------- 바텀시트 내용 ----------------

/**
 * "프로필 꾸미기" 바텀시트 안쪽. 바텀시트 자체(ModalBottomSheet)는 MyPageScreen.kt에서 띄움.
 * 안쪽 여백은 하루 바텀시트(MyPageDayActivitySheet.kt)와 같게 좌우 24dp, 아래 16dp.
 *   onPickColor : 색 동그라미를 누름 ("#DCEAFF" 같은 글자)
 *   onPickPhoto : [앨범에서 사진 고르기] → 사진 선택기
 *   onDeletePhoto: [사진 지우기]
 * 저장 중(ui.profileSaving)에는 모든 버튼을 막음
 */
@Composable
internal fun ProfileEditSheet(
    ui: MyPageUiState,
    onPickColor: (String) -> Unit,
    onPickPhoto: () -> Unit,
    onDeletePhoto: () -> Unit,
) {
    val enabled = !ui.profileSaving
    val selected = normalizeProfileColor(ui.profileColor)
    Column(
        Modifier
            .fillMaxWidth()
            // 가로 화면이나 큰 글꼴에서 아래 버튼이 잘리지 않게 스크롤
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
    ) {
        Text("프로필 꾸미기", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
        Spacer(Modifier.height(16.dp))

        // 미리보기: 고른 색·사진이 바로 여기 보임 (뒤의 마이페이지 동그라미는 시트 그림자에 가려 흐림)
        ProfileAvatar(ui.profileColor, ui.profileImageUrl, PREVIEW_SIZE, Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(20.dp))

        Text("바탕색", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        if (ui.profileImageUrl != null) {
            // 사진이 있으면 바탕색이 사진에 가려서 안 보임 → 헷갈리지 않게 알려줌
            Text(
                "사진을 지우면 바탕색이 보여요.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(12.dp))

        // 색 8개를 4개씩 두 줄로 (한 줄에 8개면 동그라미가 너무 작아져서)
        ProfileColorCodes.chunked(4).forEachIndexed { row, codes ->
            if (row > 0) Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                codes.forEachIndexed { i, code ->
                    ColorSwatch(
                        code = code,
                        name = PROFILE_COLOR_NAMES[row * 4 + i],
                        selected = code == selected,
                        enabled = enabled,
                        onClick = { onPickColor(code) },
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))

        // 사진 버튼 줄: [앨범에서 사진 고르기] [사진 지우기(사진이 있을 때만)]
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onPickPhoto,
                enabled = enabled,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f),
            ) { Text("앨범에서 사진 고르기", maxLines = 1) }
            if (ui.profileImageUrl != null) {
                OutlinedButton(
                    onClick = onDeletePhoto,
                    enabled = enabled,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                ) { Text("사진 지우기", maxLines = 1) }
            }
        }
        Spacer(Modifier.height(12.dp))

        // 상태 한 줄: 저장 중 / 실패 / 성공. 높이를 고정해서 글자가 생기고 사라져도 시트 높이가 흔들리지 않음
        Box(Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.CenterStart) {
            when {
                ui.profileSaving -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("저장하고 있어요…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                ui.profileError != null -> Text(ui.profileError, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                ui.profileNotice != null -> Text(ui.profileNotice, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/**
 * 색 동그라미 하나. 고른 색은 보라(primary) 테두리 + 가운데 체크.
 * 안 고른 색은 연한 테두리(outlineVariant)를 둘러서 흰 시트 위에서도 동그라미 모양이 보이게 함
 */
@Composable
private fun ColorSwatch(code: String, name: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(SWATCH_SIZE)
            .clip(CircleShape)
            .background(profileColorOf(code))
            .border(
                if (selected) 3.dp else 1.dp,
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                CircleShape,
            )
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = "바탕색 $name" },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }
}

// ---------------- 올릴 사진 만들기 ----------------

/**
 * 사진 선택기에서 고른 사진(uri)을 올리기 좋게 줄임: 긴 변 PROFILE_UPLOAD_MAX_SIDE(1024px) 이하의 JPEG.
 * 지도 화면 인증 사진(MapScreen.kt의 toUploadJpeg)과 같은 방식이고, 줄이는 비율도 같은 sampleSizeFor를 씀.
 * 사진에 적힌 회전 정보(EXIF)를 반영해서 세로로 찍은 사진이 눕지 않게 함.
 * 읽지 못하면 예외를 던짐 (부르는 곳에서 PROFILE_PHOTO_READ_FAIL로 바꿈). 무거워서 IO 스레드에서 부름
 */
internal fun ContentResolver.toProfileJpeg(uri: Uri): ByteArray {
    val bitmap = if (Build.VERSION.SDK_INT >= 28) {
        // ImageDecoder는 EXIF 회전을 알아서 반영해서 읽어 줌
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(this, uri)) { decoder, info, _ ->
            decoder.setTargetSampleSize(sampleSizeFor(maxOf(info.size.width, info.size.height), PROFILE_UPLOAD_MAX_SIDE))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE // 기본값(하드웨어 비트맵)은 compress가 안 됨
        }
    } else {
        decodeLegacy(uri)
    }
    // JPEG에는 투명이 없어서 투명 PNG(스티커, 캡처)를 그대로 압축하면 투명한 곳이 검게 나옴 → 흰 바탕 위에 그려서 압축
    val opaque = if (bitmap.hasAlpha()) {
        Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888).also {
            val canvas = android.graphics.Canvas(it)
            canvas.drawColor(android.graphics.Color.WHITE)
            canvas.drawBitmap(bitmap, 0f, 0f, null)
        }
    } else {
        bitmap
    }
    return ByteArrayOutputStream().also { opaque.compress(Bitmap.CompressFormat.JPEG, PROFILE_JPEG_QUALITY, it) }.toByteArray()
}

/** Android 8(API 26, 27)용: ImageDecoder가 없어서 BitmapFactory로 줄여 읽고 EXIF 회전은 직접 돌림 */
private fun ContentResolver.decodeLegacy(uri: Uri): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "그림 파일이 아님" }
    // inSampleSize는 2의 배수로 내려 맞춰져서 긴 변이 1024를 조금 넘을 수 있음 (서버가 다시 줄이니 괜찮음)
    val options = BitmapFactory.Options().apply {
        inSampleSize = sampleSizeFor(maxOf(bounds.outWidth, bounds.outHeight), PROFILE_UPLOAD_MAX_SIDE)
    }
    val decoded = openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        ?: error("사진을 읽지 못함")
    val orientation = runCatching {
        openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
    }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
    val degrees = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> return decoded // 뒤집기 같은 드문 값은 그대로 둠
    }
    return Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, Matrix().apply { postRotate(degrees) }, true)
}
