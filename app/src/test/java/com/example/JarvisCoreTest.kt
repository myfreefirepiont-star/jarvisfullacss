package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.OfflineFallbackEngine
import com.example.data.local.JarvisDatabase
import com.example.data.local.MemoryEntity
import com.example.data.local.NoteEntity
import com.example.data.local.TaskEntity
import com.example.domain.AppLanguage
import com.example.domain.LanguageHelper
import com.example.domain.MathEvaluator
import com.example.domain.SmartMode
import com.example.service.device.DeviceControlManager
import com.example.service.voice.WakeWordDetector
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisCoreTest {

    private lateinit var context: Context
    private lateinit var db: JarvisDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, JarvisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `language detection identifies Persian and English accurately`() {
        assertEquals(AppLanguage.FA, LanguageHelper.detectLanguage("سلام جرویس وضعیت باتری چنده؟"))
        assertEquals(AppLanguage.EN, LanguageHelper.detectLanguage("Hey Jarvis check battery status"))
    }

    @Test
    fun `persian digits and jalali calendar conversion work`() {
        assertEquals("۱۴۰۵", LanguageHelper.toPersianDigits("1405"))
        val (jy, jm, jd) = LanguageHelper.gregorianToJalali(2026, 3, 21)
        assertEquals(1405, jy)
        assertEquals(1, jm)
        assertEquals(1, jd)
    }

    @Test
    fun `math evaluator computes arithmetic safely`() {
        val res = MathEvaluator.evaluate("(12 + 8) * 3 - 10 / 2")
        assertTrue(res.isSuccess)
        assertEquals(55.0, res.getOrThrow(), 0.0001)
        assertTrue(MathEvaluator.evaluate("5 / 0").isFailure)
    }

    @Test
    fun `wake word detector matches Persian and English phrases`() {
        assertTrue(WakeWordDetector.containsWakePhrase("Hey Jarvis open camera"))
        assertTrue(WakeWordDetector.containsWakePhrase("هی جارویس ساعت چنده"))
        assertTrue(WakeWordDetector.containsWakePhrase("جارویس بیدارم"))
        assertFalse(WakeWordDetector.containsWakePhrase("سلام خوبی"))
        assertEquals("open camera", WakeWordDetector.stripWakePhrase("Hey Jarvis open camera"))
    }

    @Test
    fun `room persistence stores notes, tasks, and memories`() = runTest {
        db.noteDao().upsert(NoteEntity(title = "جلسه", content = "معماری جرویس", isPinned = true))
        db.taskDao().upsert(TaskEntity(title = "تست واحد", priority = "HIGH"))
        db.memoryDao().upsert(MemoryEntity(category = "PREFERENCE", content = "پاسخ کوتاه به فارسی"))

        assertEquals(1, db.noteDao().observeAll().first().size)
        assertEquals(1, db.taskDao().observeAll().first().size)
        assertEquals(1, db.memoryDao().getApprovedMemories().size)
    }

    @Test
    fun `offline engine handles local math and note saving honestly`() = runTest {
        val engine = OfflineFallbackEngine(db, DeviceControlManager(context))
        val mathOutEn = engine.handleLocalCommand("25 * 4 + 10", "J.A.R.V.I.S.", "آفلاین")
        assertTrue(mathOutEn.contains("110"))

        val mathOutFa = engine.handleLocalCommand("حساب کن 25 * 4 + 10", "J.A.R.V.I.S.", "آفلاین")
        assertTrue(mathOutFa.contains("۱۱۰"))

        val noteOut = engine.handleLocalCommand("یادداشت: خرید باتری", "J.A.R.V.I.S.", "آفلاین")
        assertTrue(noteOut.contains("ذخیره"))
        assertEquals(1, db.noteDao().getAllOnce().size)
    }

    @Test
    fun `smart mode lookup returns expected modes`() {
        assertEquals(SmartMode.VISION, SmartMode.fromId("vision"))
        assertEquals(SmartMode.SLEEP, SmartMode.fromId("sleep"))
        assertEquals(SmartMode.NORMAL, SmartMode.fromId("unknown_id"))
    }
}
