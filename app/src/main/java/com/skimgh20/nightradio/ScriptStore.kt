package com.skimgh20.nightradio

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * 대본 한 편.
 * @param id 고유 번호
 * @param title 대본 제목 (예: "1회 · 시동 끄기 전 1분")
 * @param targetSec 목표 시간(초)
 * @param body 프롬프터에 흘려줄 대사 본문
 */
data class Script(
    val id: Long,
    val title: String,
    val targetSec: Int,
    val body: String
)

/**
 * 대본은 SharedPreferences에 JSON 문자열로 저장한다. (외부 DB/라이브러리 없이 동작)
 */
object ScriptStore {

    private const val PREFS = "night_radio"
    private const val KEY_SCRIPTS = "scripts_json"
    private const val KEY_CURRENT = "current_script_id"
    private const val KEY_SEEDED = "seeded_v1"
    const val KEY_SPEED = "speed_level"
    const val KEY_FONT = "font_level"

    const val DEFAULT_SCRIPT_BODY =
        "(한숨 한 번 쉬고 1초 정적)\n" +
            "\n" +
            "퇴근하고 주차 딱 했는데,\n" +
            "차에서 바로 내리기 싫을 때 있잖아요.\n" +
            "\n" +
            "집에 들어가면 또 씻고 할 일 많은데,\n" +
            "시동 끄기 전 이 1분이\n" +
            "제일 조용하고 내 시간 같아요.\n" +
            "\n" +
            "오늘도 별일 없이 하루 잘 버텼습니다.\n" +
            "\n" +
            "지금 막 퇴근하신 분들,\n" +
            "다들 고생하셨어요.\n" +
            "저도 이제 들어갑니다."

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(context: Context): MutableList<Script> {
        val out = mutableListOf<Script>()
        val raw = prefs(context).getString(KEY_SCRIPTS, null) ?: return out
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val body = o.optString("body", "")
                if (body.isBlank()) continue
                out.add(
                    Script(
                        id = o.optLong("id", (i + 1).toLong()),
                        title = o.optString("title", "대본 " + (i + 1)),
                        targetSec = o.optInt("targetSec", 25),
                        body = body
                    )
                )
            }
        } catch (ignored: Exception) {
            // 저장된 값이 깨졌으면 빈 목록에서 다시 시작한다.
        }
        return out
    }

    fun save(context: Context, scripts: List<Script>) {
        val arr = JSONArray()
        for (s in scripts) {
            val o = JSONObject()
            o.put("id", s.id)
            o.put("title", s.title)
            o.put("targetSec", s.targetSec)
            o.put("body", s.body)
            arr.put(o)
        }
        prefs(context).edit().putString(KEY_SCRIPTS, arr.toString()).apply()
    }

    fun currentId(context: Context): Long = prefs(context).getLong(KEY_CURRENT, 0L)

    fun setCurrentId(context: Context, id: Long) {
        prefs(context).edit().putLong(KEY_CURRENT, id).apply()
    }

    /** 첫 실행 때 기본 대본 1편을 넣어 둔다. */
    fun ensureSeeded(context: Context) {
        val p = prefs(context)
        if (p.getBoolean(KEY_SEEDED, false) && load(context).isNotEmpty()) return
        val seed = Script(
            id = 1L,
            title = "1회 · 시동 끄기 전 1분",
            targetSec = 25,
            body = DEFAULT_SCRIPT_BODY
        )
        save(context, listOf(seed))
        setCurrentId(context, seed.id)
        p.edit().putBoolean(KEY_SEEDED, true).apply()
    }
}
