package com.skimgh20.nightradio

import android.os.Looper
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.button.MaterialButton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * 화면이 실제로 만들어지는지, 프롬프터 버튼이 상태를 바꾸는지 확인하는 스모크 테스트.
 * (기기 없이 JVM에서 Robolectric으로 돌린다.)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainActivitySmokeTest {

    private fun launch(): MainActivity =
        Robolectric.buildActivity(MainActivity::class.java).setup().get()

    @Test
    fun `기본 대본이 들어 있고 화면이 뜬다`() {
        val activity = launch()
        val title = activity.findViewById<TextView>(R.id.scriptTitleText)
        val prompt = activity.findViewById<TextView>(R.id.promptText)
        val timer = activity.findViewById<TextView>(R.id.timerText)

        assertEquals("1회 · 시동 끄기 전 1분", title.text.toString())
        assertTrue(prompt.text.toString().contains("시동 끄기 전 이 1분이"))
        assertTrue(prompt.text.toString().contains("저도 이제 들어갑니다."))
        assertEquals("00:00 / 00:25", timer.text.toString())
    }

    @Test
    fun `재생하면 타이머가 흐르고 일시정지하면 멈춘다`() {
        val activity = launch()
        val play = activity.findViewById<MaterialButton>(R.id.playButton)
        val timer = activity.findViewById<TextView>(R.id.timerText)

        play.performClick()
        assertEquals("❚❚ 일시정지", play.text.toString())

        // 40ms 틱으로 누적하므로 3.1초를 흘려 3초대에 들어오게 한다.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(3100))
        assertEquals("00:03 / 00:25", timer.text.toString())

        play.performClick()
        assertEquals("▶ 재생", play.text.toString())
        // 40ms 틱으로 누적하므로 3.1초를 흘려 3초대에 들어오게 한다.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(3100))
        assertEquals("00:03 / 00:25", timer.text.toString())
    }

    @Test
    fun `처음으로 누르면 타이머가 0으로 돌아간다`() {
        val activity = launch()
        activity.findViewById<MaterialButton>(R.id.playButton).performClick()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        activity.findViewById<MaterialButton>(R.id.restartButton).performClick()
        assertEquals("00:00 / 00:25", activity.findViewById<TextView>(R.id.timerText).text.toString())
    }

    @Test
    fun `속도와 글자 크기는 3단계로 돌아간다`() {
        val activity = launch()
        val speed = activity.findViewById<MaterialButton>(R.id.speedButton)
        val font = activity.findViewById<MaterialButton>(R.id.fontButton)

        assertEquals("속도 보통", speed.text.toString())
        speed.performClick()
        assertEquals("속도 빠름", speed.text.toString())
        speed.performClick()
        assertEquals("속도 느림", speed.text.toString())
        speed.performClick()
        assertEquals("속도 보통", speed.text.toString())

        assertEquals("글자 보통", font.text.toString())
        font.performClick()
        assertEquals("글자 크게", font.text.toString())
        font.performClick()
        assertEquals("글자 작게", font.text.toString())
    }

    @Test
    fun `대본 저장소는 저장한 대본을 다시 읽는다`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        ScriptStore.ensureSeeded(context)
        val loaded = ScriptStore.load(context)
        assertTrue(loaded.isNotEmpty())
        assertEquals(ScriptStore.DEFAULT_SCRIPT_BODY, loaded.first().body)

        val extra = Script(99L, "테스트 대본", 40, "한 줄 대본")
        ScriptStore.save(context, loaded + extra)
        val reloaded = ScriptStore.load(context)
        assertEquals(2, reloaded.size)
        assertEquals("테스트 대본", reloaded.last().title)
        assertEquals(40, reloaded.last().targetSec)
    }

    @Test
    fun `녹음 버튼이 시작과 정지를 오간다`() {
        val activity = launch()
        shadowOf(activity).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        val record = activity.findViewById<MaterialButton>(R.id.recordButton)
        val badge = activity.findViewById<TextView>(R.id.onAirBadge)

        record.performClick()
        assertEquals("■ 녹음 정지", record.text.toString())

        record.performClick()
        assertEquals("● 녹음 시작", record.text.toString())
        assertEquals("● ON AIR", badge.text.toString())
    }
}
