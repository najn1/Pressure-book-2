package com.pressurediary.app

import com.pressurediary.app.logic.ImageSizing
import com.pressurediary.app.logic.ScanErrors
import com.pressurediary.app.logic.ScanFailure
import com.pressurediary.app.logic.ScanStage
import com.pressurediary.app.logic.UpdateLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanAndUpdateLogicTest {
    @Test fun smallImageIsNotScaled() = assertEquals(1, ImageSizing.sampleSize(1280, 720, 1920))
    @Test fun largePhotoIsHalvedUntilItFits() {
        assertEquals(2, ImageSizing.sampleSize(4000, 3000, 2500))
        assertEquals(4, ImageSizing.sampleSize(4000, 3000, 1920))
        assertEquals(8, ImageSizing.sampleSize(8000, 6000, 1920))
    }
    @Test fun exifRotations() {
        assertEquals(90, ImageSizing.rotationDegrees(6))
        assertEquals(180, ImageSizing.rotationDegrees(3))
        assertEquals(270, ImageSizing.rotationDegrees(8))
        assertEquals(0, ImageSizing.rotationDegrees(1))
        assertEquals(0, ImageSizing.rotationDegrees(2))
    }
    @Test fun emptyOrTinyPhotoIsRejected() {
        assertEquals(ScanStage.CHECK_SIZE, ScanErrors.checkPhotoSize(0)?.stage)
        assertNotNull(ScanErrors.checkPhotoSize(100))
        assertNull(ScanErrors.checkPhotoSize(500_000))
    }
    @Test fun failureKeepsRealCause() {
        val cause = IllegalStateException("camera in use")
        val failure = ScanErrors.from(ScanStage.PREVIEW, cause)
        assertSame(cause, failure.cause)
        assertEquals(ScanStage.PREVIEW, failure.stage)
    }
    @Test fun scanFailureIsNotWrappedTwice() {
        val original = ScanFailure(ScanStage.CAPTURE, "x")
        assertSame(original, ScanErrors.from(ScanStage.READ_IMAGE, original))
    }
    @Test fun outOfMemoryGetsSpecificMessage() =
        assertTrue(ScanErrors.from(ScanStage.READ_IMAGE, OutOfMemoryError()).userMessage.contains("слишком большое"))

    @Test fun newerVersionCode() {
        assertTrue(UpdateLogic.isNewer(6, 5))
        assertFalse(UpdateLogic.isNewer(5, 5))
        assertFalse(UpdateLogic.isNewer(4, 5))
    }
    @Test fun versionNames() {
        assertEquals(listOf(2, 6, 0), UpdateLogic.parseName("2.6"))
        assertEquals(0, UpdateLogic.compareNames("2.6", "v2.6.0"))
        assertTrue(UpdateLogic.compareNames("2.6", "2.1.5") > 0)
        assertTrue(UpdateLogic.compareNames("2.10", "2.9") > 0)
    }
    @Test fun autoCheckSchedule() {
        assertTrue(UpdateLogic.shouldAutoCheck(0, 1000))
        assertFalse(UpdateLogic.shouldAutoCheck(1000, 1000 + 3_600_000))
        assertTrue(UpdateLogic.shouldAutoCheck(1000, 1000 + UpdateLogic.CHECK_INTERVAL_MS))
        assertTrue(UpdateLogic.shouldAutoCheck(10_000, 5_000)) // часы переведены назад
    }
    @Test fun postponeAppliesOnlyToThatVersion() {
        assertTrue(UpdateLogic.isPostponed(6, 10_000, 6, 5_000))
        assertFalse(UpdateLogic.isPostponed(6, 10_000, 7, 5_000))
        assertFalse(UpdateLogic.isPostponed(6, 10_000, 6, 10_000))
    }
    @Test fun sha256Format() {
        assertTrue(UpdateLogic.isSha256("a".repeat(64)))
        assertFalse(UpdateLogic.isSha256("g".repeat(64)))
        assertFalse(UpdateLogic.isSha256("abc"))
    }
    @Test fun sizeText() {
        assertEquals("1 КБ", UpdateLogic.formatSize(1))
        assertEquals("10.0 МБ", UpdateLogic.formatSize(10L * 1024 * 1024))
    }
}

class RelativeTest {
    @Test fun agoText() {
        assertEquals("только что", com.pressurediary.app.logic.Relative.ago(1_000, 1_000))
        assertEquals("только что", com.pressurediary.app.logic.Relative.ago(5_000, 1_000))
        assertEquals("5 мин назад", com.pressurediary.app.logic.Relative.ago(0, 5 * 60_000))
        assertEquals("3 ч назад", com.pressurediary.app.logic.Relative.ago(0, 3 * 3_600_000L))
        assertEquals("2 дн. назад", com.pressurediary.app.logic.Relative.ago(0, 2 * 86_400_000L))
    }
}
