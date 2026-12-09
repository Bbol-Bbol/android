package com.bbolbbol.app.ui.review

import com.bbolbbol.app.data.PlaceReviewRequest
import com.bbolbbol.app.data.ReviewTagCount
import com.bbolbbol.app.data.WritableVisit
import com.bbolbbol.app.ui.map.QuestReviewUi
import com.bbolbbol.app.ui.map.afterWriteSuccess
import com.bbolbbol.app.ui.map.quickPickTags
import com.bbolbbol.app.ui.mypage.PickedPhoto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** 쓰기 시트의 사진 붙이기와 축하 창의 빠른 키워드 (화면 없이 규칙만) */
class ReviewPhotoTest {
    private val photo = PickedPhoto(byteArrayOf(1, 2, 3), preview = null)
    private val writing = editorForWrite(WritableVisit(41, "2026-12-09T14:10:00"))
    private val editing = ReviewEditorState(EditorTarget.Edit(52, "2026-12-09T14:10:00"), ReviewDraft("좋아요"), savedPhotoUrl = "/files/reviews/a.jpg")

    @Test
    fun `새로 쓸 때 사진을 고르면 적던 것이 되고 도로 빼면 아니다`() {
        val picked = writing.withPhoto(photo)
        assertSame(photo, picked.draft.photo)
        assertTrue(picked.needsDiscardConfirm)
        val removed = picked.withPhoto(null)
        assertNull(removed.draft.photo)
        assertFalse(removed.draft.removePhoto) // 서버에 붙어 있던 사진이 없으니 뗄 것도 없음
        assertFalse(removed.needsDiscardConfirm)
    }

    @Test
    fun `고칠 때 붙어 있던 사진을 빼면 떼기로 하고 새로 고르면 바꾼다`() {
        assertEquals("/files/reviews/a.jpg", editing.shownSavedPhotoUrl)
        val removed = editing.withPhoto(null)
        assertTrue(removed.draft.removePhoto)
        assertNull(removed.shownSavedPhotoUrl)
        assertTrue(removed.needsDiscardConfirm)
        val replaced = removed.withPhoto(photo)
        assertFalse(replaced.draft.removePhoto) // 올리면 서버가 바꿔 주므로 따로 떼지 않음
        assertNull(replaced.shownSavedPhotoUrl)
    }

    @Test
    fun `보내는 중에는 사진을 바꾸지 않는다`() {
        val sending = writing.copy(sending = true)
        assertSame(sending, sending.withPhoto(photo))
    }

    @Test
    fun `남기기를 누르면 사진과 떼기 여부가 보낼 것에 담긴다`() {
        val sent = writing.withContent("좋아요").withPhoto(photo).beginSubmit(reviewTagList()).send
        assertEquals(ReviewSubmission(EditorTarget.Write(41, "2026-12-09T14:10:00"), PlaceReviewRequest("좋아요", emptyList()), photo), sent)
        assertTrue(editing.withPhoto(null).beginSubmit(reviewTagList()).send!!.removePhoto)
        // 사진을 안 건드리면 예전과 같음
        val plain = editing.beginSubmit(reviewTagList()).send!!
        assertNull(plain.photo)
        assertFalse(plain.removePhoto)
    }

    @Test
    fun `사진만 못 올렸으면 남겼다는 말 대신 그 사실을 알린다`() {
        val sending = PlaceReviewUiState(editor = writing.copy(sending = true))
        assertEquals(WRITTEN_NOTICE, sending.afterSubmitSuccess().state.notice)
        val failed = sending.afterSubmitSuccess(photoDone = false)
        assertEquals(PHOTO_FAILED_NOTICE, failed.state.notice)
        assertNull(failed.state.editor) // 한줄평은 남았으므로 시트는 닫고 목록을 다시 받음
        assertTrue(failed.reload)
        // 지도 화면: 버튼 자리의 글이 바뀜
        val map = QuestReviewUi(placeId = 7, editor = writing.copy(sending = true))
        assertFalse(map.afterWriteSuccess(41).photoFailed)
        assertTrue(map.afterWriteSuccess(41, photoDone = false).photoFailed)
    }

    @Test
    fun `축하 창에는 이 장소에서 많이 고른 키워드가 앞에 오고 나머지는 서버 순서로 채운다`() {
        val popular = listOf(ReviewTagCount("MORNING", "아침 추천", "TIP", 5), ReviewTagCount("GONE", "없어진 키워드", "MOOD", 3), ReviewTagCount("QUIET", "조용해요", "MOOD", 2))
        assertEquals(listOf("MORNING", "QUIET", "COZY", "PHOTO_SPOT"), quickPickTags(reviewTagList(), popular).map { it.code })
        assertEquals(listOf("COZY", "QUIET"), quickPickTags(reviewTagList(), emptyList(), count = 2).map { it.code })
    }
}
