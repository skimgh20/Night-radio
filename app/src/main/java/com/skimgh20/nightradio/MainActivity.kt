package com.skimgh20.nightradio

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager
import android.widget.EditText
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.google.android.material.button.MaterialButton
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    // 화면 요소
    private lateinit var onAirBadge: TextView
    private lateinit var timerText: TextView
    private lateinit var scriptTitleText: TextView
    private lateinit var prompterScroll: ScrollView
    private lateinit var promptText: TextView
    private lateinit var playButton: MaterialButton
    private lateinit var restartButton: MaterialButton
    private lateinit var speedButton: MaterialButton
    private lateinit var fontButton: MaterialButton
    private lateinit var recordButton: MaterialButton
    private lateinit var recordingsButton: MaterialButton
    private lateinit var recStatus: TextView

    // 대본
    private val scripts = mutableListOf<Script>()
    private var current: Script? = null

    // 프롬프터 상태
    private val handler = Handler(Looper.getMainLooper())
    private var playing = false
    private var elapsedMs = 0L
    private var lastTickMs = 0L
    private var scrollRemainder = 0f
    private var speedLevel = 2
    private var fontLevel = 2

    // 녹음 상태
    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var recordingStartedAt = 0L
    private var player: MediaPlayer? = null

    private val requestAudioPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                startRecording()
            } else {
                toast("마이크 권한이 없으면 녹음할 수 없어요")
                recStatus.text = "마이크 권한 거부됨 · 설정 > 앱 > 밤 라디오에서 허용"
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        bindViews()

        ScriptStore.ensureSeeded(this)
        scripts.clear()
        scripts.addAll(ScriptStore.load(this))

        val prefs = ScriptStore.prefs(this)
        speedLevel = prefs.getInt(ScriptStore.KEY_SPEED, 2).coerceIn(1, 3)
        fontLevel = prefs.getInt(ScriptStore.KEY_FONT, 2).coerceIn(1, 3)
        updateSpeedLabel()
        updateFontLabel()

        wireButtons()
        reloadCurrent()
    }

    private fun bindViews() {
        onAirBadge = findViewById(R.id.onAirBadge)
        timerText = findViewById(R.id.timerText)
        scriptTitleText = findViewById(R.id.scriptTitleText)
        prompterScroll = findViewById(R.id.prompterScroll)
        promptText = findViewById(R.id.promptText)
        playButton = findViewById(R.id.playButton)
        restartButton = findViewById(R.id.restartButton)
        speedButton = findViewById(R.id.speedButton)
        fontButton = findViewById(R.id.fontButton)
        recordButton = findViewById(R.id.recordButton)
        recordingsButton = findViewById(R.id.recordingsButton)
        recStatus = findViewById(R.id.recStatus)
    }

    private fun wireButtons() {
        playButton.setOnClickListener {
            if (playing) pausePlayback() else startPlayback()
        }
        restartButton.setOnClickListener { restartPrompter() }
        speedButton.setOnClickListener {
            speedLevel = if (speedLevel >= 3) 1 else speedLevel + 1
            ScriptStore.prefs(this).edit().putInt(ScriptStore.KEY_SPEED, speedLevel).apply()
            updateSpeedLabel()
        }
        fontButton.setOnClickListener {
            fontLevel = if (fontLevel >= 3) 1 else fontLevel + 1
            ScriptStore.prefs(this).edit().putInt(ScriptStore.KEY_FONT, fontLevel).apply()
            updateFontLabel()
            promptText.setTextSize(FONT_SIZES[fontLevel - 1])
        }
        pickScriptButton()
        addScriptButton()
        editScriptButton()
        deleteScriptButton()
        recordButton.setOnClickListener { onRecordClicked() }
        recordingsButton.setOnClickListener { showRecordings() }
    }

    // ---------------------------------------------------------------- 대본

    private fun reloadCurrent() {
        val id = ScriptStore.currentId(this)
        current = scripts.firstOrNull { it.id == id } ?: scripts.firstOrNull()
        current?.let { ScriptStore.setCurrentId(this, it.id) }
        renderScript()
    }

    private fun renderScript() {
        val script = current ?: run {
            scriptTitleText.text = "대본이 없어요 · 추가를 눌러 새로 만들어 주세요"
            promptText.text = ""
            return
        }
        pausePlayback()
        elapsedMs = 0L
        scrollRemainder = 0f
        scriptTitleText.text = script.title
        promptText.text = script.body
        promptText.setTextSize(FONT_SIZES[fontLevel - 1])
        updateTimer()
        prompterScroll.post { prompterScroll.scrollTo(0, 0) }
    }

    private fun selectScript(script: Script) {
        ScriptStore.setCurrentId(this, script.id)
        reloadCurrent()
    }

    private fun pickScriptButton() {
        findViewById<MaterialButton>(R.id.pickScriptBtn).setOnClickListener {
            if (scripts.isEmpty()) {
                toast("대본이 없어요. 추가로 새 대본을 만들어 주세요")
                return@setOnClickListener
            }
            val labels = scripts.map { s ->
                (if (s.id == current?.id) "✓ " else "   ") + s.title + "  (" + s.targetSec + "초)"
            }.toTypedArray()
            AlertDialog.Builder(this)
                .setTitle(R.string.dialog_pick_title)
                .setItems(labels) { _, which -> selectScript(scripts[which]) }
                .setNegativeButton(R.string.action_close, null)
                .show()
        }
    }

    private fun addScriptButton() {
        findViewById<MaterialButton>(R.id.addScriptBtn).setOnClickListener {
            showScriptEditDialog(null)
        }
    }

    private fun editScriptButton() {
        findViewById<MaterialButton>(R.id.editScriptBtn).setOnClickListener {
            val script = current
            if (script == null) toast("수정할 대본이 없어요") else showScriptEditDialog(script)
        }
    }

    private fun deleteScriptButton() {
        findViewById<MaterialButton>(R.id.delScriptBtn).setOnClickListener {
            val script = current ?: return@setOnClickListener
            if (scripts.size <= 1) {
                toast("마지막 대본은 삭제할 수 없어요")
                return@setOnClickListener
            }
            AlertDialog.Builder(this)
                .setTitle("대본 삭제")
                .setMessage("'" + script.title + "' 대본을 지울까요?")
                .setPositiveButton("삭제") { _, _ ->
                    scripts.removeAll { it.id == script.id }
                    ScriptStore.save(this, scripts)
                    val next = scripts.firstOrNull()
                    if (next != null) ScriptStore.setCurrentId(this, next.id)
                    reloadCurrent()
                }
                .setNegativeButton(R.string.action_cancel, null)
                .show()
        }
    }

    private fun showScriptEditDialog(existing: Script?) {
        val view = layoutInflater.inflate(R.layout.dialog_script_edit, null)
        val titleInput = view.findViewById<EditText>(R.id.scriptTitleInput)
        val targetInput = view.findViewById<EditText>(R.id.scriptTargetInput)
        val bodyInput = view.findViewById<EditText>(R.id.scriptBodyInput)

        if (existing != null) {
            titleInput.setText(existing.title)
            targetInput.setText(existing.targetSec.toString())
            bodyInput.setText(existing.body)
        } else {
            targetInput.setText("25")
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle(if (existing == null) R.string.dialog_script_add else R.string.dialog_script_edit)
            .setView(view)
            .setPositiveButton(R.string.action_save, null)
            .setNegativeButton(R.string.action_cancel, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val title = titleInput.text.toString().trim()
                val body = bodyInput.text.toString().trim()
                val target = targetInput.text.toString().trim().toIntOrNull() ?: 0
                when {
                    title.isEmpty() -> {
                        toast("제목을 넣어 주세요")
                        return@setOnClickListener
                    }
                    body.isEmpty() -> {
                        toast("대본 내용을 넣어 주세요")
                        return@setOnClickListener
                    }
                    target < 5 || target > 3600 -> {
                        toast("목표 시간은 5~3600초 사이로 넣어 주세요")
                        return@setOnClickListener
                    }
                }
                if (existing == null) {
                    val created = Script(System.currentTimeMillis(), title, target, body)
                    scripts.add(created)
                    ScriptStore.setCurrentId(this, created.id)
                } else {
                    val index = scripts.indexOfFirst { it.id == existing.id }
                    val updated = existing.copy(title = title, targetSec = target, body = body)
                    if (index >= 0) scripts[index] = updated else scripts.add(updated)
                    ScriptStore.setCurrentId(this, updated.id)
                }
                ScriptStore.save(this, scripts)
                reloadCurrent()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    // ---------------------------------------------------------------- 프롬프터

    private val ticker = object : Runnable {
        override fun run() {
            if (!playing) return
            val now = SystemClock.elapsedRealtime()
            val delta = now - lastTickMs
            lastTickMs = now
            elapsedMs += delta
            val targetMs = (current?.targetSec ?: 25).toLong() * 1000L
            if (elapsedMs >= targetMs) {
                elapsedMs = targetMs
                updateTimer()
                autoScroll(delta)
                pausePlayback()
                toast("대본 끝 · 수고하셨어요")
                return
            }
            updateTimer()
            autoScroll(delta)
            handler.postDelayed(this, TICK_MS)
        }
    }

    private fun autoScroll(deltaMs: Long) {
        val child = prompterScroll.getChildAt(0) ?: return
        val range = child.height - prompterScroll.height
        if (range <= 0) return
        val targetSec = (current?.targetSec ?: 25).coerceAtLeast(1)
        val factor = when (speedLevel) {
            1 -> 0.7f
            3 -> 1.5f
            else -> 1f
        }
        // 목표 시간 동안 대본이 끝까지 지나가도록 기준 속도를 잡고, 3단계로 가감한다.
        val pxPerSecond = (range.toFloat() / targetSec.toFloat()) * factor
        scrollRemainder += pxPerSecond * (deltaMs / 1000f)
        val step = scrollRemainder.toInt()
        if (step != 0) {
            scrollRemainder -= step
            prompterScroll.scrollBy(0, step)
        }
    }

    private fun startPlayback() {
        if (current == null) {
            toast("먼저 대본을 골라 주세요")
            return
        }
        if (elapsedMs >= (current?.targetSec ?: 25).toLong() * 1000L) {
            restartPrompter()
        }
        playing = true
        lastTickMs = SystemClock.elapsedRealtime()
        playButton.setText(R.string.btn_pause)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        handler.removeCallbacks(ticker)
        handler.post(ticker)
        updateOnAir()
    }

    private fun pausePlayback() {
        if (!playing) {
            updateOnAir()
            return
        }
        playing = false
        handler.removeCallbacks(ticker)
        playButton.setText(R.string.btn_play)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        updateOnAir()
    }

    private fun restartPrompter() {
        elapsedMs = 0L
        scrollRemainder = 0f
        lastTickMs = SystemClock.elapsedRealtime()
        updateTimer()
        prompterScroll.scrollTo(0, 0)
    }

    private fun updateTimer() {
        val targetSec = (current?.targetSec ?: 0).toLong()
        timerText.text = formatTime(elapsedMs) + " / " + formatTime(targetSec * 1000L)
    }

    private fun formatTime(ms: Long): String {
        val totalSec = (ms / 1000L).toInt()
        return String.format(Locale.US, "%02d:%02d", totalSec / 60, totalSec % 60)
    }

    private fun updateSpeedLabel() {
        val label = when (speedLevel) {
            1 -> "속도 느림"
            3 -> "속도 빠름"
            else -> "속도 보통"
        }
        speedButton.text = label
    }

    private fun updateFontLabel() {
        val label = when (fontLevel) {
            1 -> "글자 작게"
            3 -> "글자 크게"
            else -> "글자 보통"
        }
        fontButton.text = label
    }

    private fun updateOnAir() {
        val live = playing || recorder != null
        onAirBadge.setBackgroundResource(if (live) R.drawable.bg_badge_live else R.drawable.bg_badge_idle)
        onAirBadge.setTextColor(
            ContextCompat.getColor(this, if (live) R.color.onair else R.color.text_dim)
        )
    }

    // ---------------------------------------------------------------- 녹음

    private fun onRecordClicked() {
        if (recorder != null) {
            stopRecording()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) startRecording() else requestAudioPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun recordingsDir(): File {
        val base = getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: filesDir
        val dir = File(base, "recordings")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun startRecording() {
        val dir = recordingsDir()
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(dir, "night_radio_" + stamp + ".m4a")
        val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(this)
        } else {
            MediaRecorder()
        }
        try {
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setAudioEncodingBitRate(128000)
            rec.setAudioSamplingRate(44100)
            rec.setOutputFile(file.absolutePath)
            rec.prepare()
            rec.start()
        } catch (e: Exception) {
            try {
                rec.release()
            } catch (ignored: Exception) {
            }
            file.delete()
            toast("녹음을 시작하지 못했어요: " + (e.message ?: "알 수 없는 오류"))
            return
        }

        recorder = rec
        recordingFile = file
        recordingStartedAt = SystemClock.elapsedRealtime()
        recordButton.setText(R.string.btn_record_stop)
        recStatus.text = "● 녹음 중 00:00 · " + file.name
        handler.post(recTicker)
        updateOnAir()
    }

    private val recTicker = object : Runnable {
        override fun run() {
            if (recorder == null) return
            val secs = ((SystemClock.elapsedRealtime() - recordingStartedAt) / 1000L).toInt()
            val name = recordingFile?.name ?: ""
            recStatus.text = String.format(
                Locale.US,
                "● 녹음 중 %02d:%02d · %s",
                secs / 60,
                secs % 60,
                name
            )
            handler.postDelayed(this, 500L)
        }
    }

    private fun stopRecording() {
        val rec = recorder ?: return
        recorder = null
        handler.removeCallbacks(recTicker)
        try {
            rec.stop()
        } catch (ignored: Exception) {
            // 너무 짧게 눌러 정지하면 stop()이 예외를 던질 수 있다.
        }
        try {
            rec.release()
        } catch (ignored: Exception) {
        }

        val file = recordingFile
        val secs = ((SystemClock.elapsedRealtime() - recordingStartedAt) / 1000L).toInt()
        recordingFile = null
        recordButton.setText(R.string.btn_record_start)
        if (file != null && file.exists() && file.length() > 0L) {
            recStatus.text = String.format(
                Locale.US,
                "저장됨 · %s (%d초) · 녹음 목록에서 재생/공유",
                file.name,
                secs
            )
        } else {
            if (file != null) file.delete()
            recStatus.text = "녹음이 저장되지 않았어요 (너무 짧았을 수 있어요)"
        }
        updateOnAir()
    }

    private fun showRecordings() {
        val files = (recordingsDir().listFiles() ?: emptyArray())
            .filter { it.isFile && it.name.endsWith(".m4a") }
            .sortedByDescending { it.lastModified() }
        if (files.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("최근 녹음")
                .setMessage("아직 저장된 녹음이 없어요.\n'녹음 시작'을 눌러 한 편 남겨 보세요.")
                .setPositiveButton(R.string.action_close, null)
                .show()
            return
        }
        val labels = files.map { f ->
            val when_ = SimpleDateFormat("M/d HH:mm", Locale.KOREA).format(Date(f.lastModified()))
            when_ + " · " + (f.length() / 1024L) + "KB"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("최근 녹음 (" + files.size + ")")
            .setItems(labels) { _, which -> showRecordingActions(files[which]) }
            .setNegativeButton(R.string.action_close, null)
            .show()
    }

    private fun showRecordingActions(file: File) {
        val options = arrayOf("재생 / 정지", "공유", "삭제")
        AlertDialog.Builder(this)
            .setTitle(file.name)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> togglePlay(file)
                    1 -> shareRecording(file)
                    2 -> confirmDeleteRecording(file)
                }
            }
            .setNegativeButton(R.string.action_close, null)
            .show()
    }

    private fun togglePlay(file: File) {
        val existing = player
        if (existing != null) {
            try {
                existing.stop()
            } catch (ignored: Exception) {
            }
            existing.release()
            player = null
            toast("재생 멈춤")
            return
        }
        try {
            val mp = MediaPlayer()
            mp.setDataSource(file.absolutePath)
            mp.setOnCompletionListener {
                it.release()
                player = null
            }
            mp.prepare()
            mp.start()
            player = mp
            toast("재생 중 · " + file.name)
        } catch (e: Exception) {
            toast("재생할 수 없어요: " + (e.message ?: "알 수 없는 오류"))
        }
    }

    private fun confirmDeleteRecording(file: File) {
        AlertDialog.Builder(this)
            .setTitle("녹음 삭제")
            .setMessage(file.name + " 파일을 지울까요?")
            .setPositiveButton("삭제") { _, _ ->
                val existing = player
                if (existing != null) {
                    try {
                        existing.stop()
                    } catch (ignored: Exception) {
                    }
                    existing.release()
                    player = null
                }
                if (file.delete()) toast("지웠어요") else toast("지우지 못했어요")
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun shareRecording(file: File) {
        try {
            val uri: Uri = FileProvider.getUriForFile(this, packageName + ".fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "audio/mp4"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "밤 라디오 녹음")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "녹음 공유"))
        } catch (e: Exception) {
            toast("공유할 수 없어요: " + (e.message ?: "알 수 없는 오류"))
        }
    }

    // ---------------------------------------------------------------- 생명주기

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        val rec = recorder
        recorder = null
        if (rec != null) {
            try {
                rec.stop()
            } catch (ignored: Exception) {
            }
            try {
                rec.release()
            } catch (ignored: Exception) {
            }
        }
        val mp = player
        player = null
        if (mp != null) {
            try {
                mp.release()
            } catch (ignored: Exception) {
            }
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val TICK_MS = 40L
        private val FONT_SIZES = floatArrayOf(19f, 24f, 30f)
    }
}
