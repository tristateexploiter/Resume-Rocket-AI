package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.CoverLetterTone
import com.example.data.model.ResumeDoc
import com.example.data.model.ResumeTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name and firestore database id from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("ResumeRocket AI", context.getString(R.string.app_name))
        assertTrue(context.getString(R.string.firestore_database_id).isNotBlank())
    }

    @Test
    fun `safe enum fallbacks prevent deserialization crashes`() {
        assertEquals(ResumeTemplate.MODERN_SLATE, ResumeTemplate.fromRaw("UNKNOWN_TEMPLATE"))
        assertEquals(ResumeTemplate.CLASSIC_EXECUTIVE, ResumeTemplate.fromRaw("CLASSIC_EXECUTIVE"))
        assertEquals(CoverLetterTone.MODERN, CoverLetterTone.fromRaw("UNKNOWN_TONE"))

        val resume = ResumeDoc(templateId = "LEGACY_VALUE")
        assertEquals(ResumeTemplate.MODERN_SLATE, resume.templateEnum())
    }
}
