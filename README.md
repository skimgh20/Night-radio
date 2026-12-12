# 밤 라디오 (Night Radio)

퇴근길 **차 안에서, 시동 끄기 직전 1분**을 찍기 위한 안드로이드 앱입니다.
프롬프터(대본 자동 스크롤) + 실제 마이크 녹음 + 녹음 재생/공유를 한 화면에서 씁니다.

- 순수 Kotlin + Android Views (AppCompat / Material), 외부 라이브러리 최소화
- `compileSdk 34` / `minSdk 24` / `targetSdk 34`, AGP 8.5.2, Gradle 8.7, JDK 17
- 빌드: `gradle assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`
- GitHub Actions 워크플로우는 `ci/build-apk.yml`에 준비되어 있습니다. 저장소의
  `.github/workflows/`에 그대로 복사해 넣으면 푸시할 때마다 APK를 빌드해 Release에 올립니다.
  (이 저장소에 파일을 올릴 때 쓰는 토큰에 `workflows` 권한이 없어서, 워크플로우 파일만은
  GitHub 웹 화면이나 권한이 있는 토큰으로 올려야 합니다.)

## 화면 구성

| 위치 | 내용 |
| --- | --- |
| 상단 | `● ON AIR` 배지(재생/녹음 중이면 빨갛게) + `00:00 / 00:25` 경과/목표 타이머 |
| 대본 줄 | 대본 선택 / 추가 / 수정 / 삭제 (SharedPreferences에 저장) |
| 가운데 | 프롬프터 — 다크 카드에 큰 글씨, 속도에 맞춰 자동 스크롤 |
| 조작 | ▶ 재생·일시정지, ↺ 처음으로, 속도 3단계(느림/보통/빠름), 글자 3단계(작게/보통/크게) |
| 녹음 | ● 녹음 시작 / ■ 녹음 정지(AAC `.m4a`), 녹음 목록에서 재생·공유·삭제 |
| 하단 | `주차 후 시동 끄기 직전에만! 내비·동네 간판 노출 주의` |

프롬프터는 **대본의 목표 시간에 맞춰 스크롤 거리를 계산**합니다. 목표 25초면 보통 속도에서
자막이 25초 동안 끝까지 지나가고, 느림은 0.7배, 빠름은 1.5배로 늘리고 줄입니다.

## 기본 탑재 대본

제목 `1회 · 시동 끄기 전 1분`, 목표 25초.

```
(한숨 한 번 쉬고 1초 정적)

퇴근하고 주차 딱 했는데,
차에서 바로 내리기 싫을 때 있잖아요.

집에 들어가면 또 씻고 할 일 많은데,
시동 끄기 전 이 1분이
제일 조용하고 내 시간 같아요.

오늘도 별일 없이 하루 잘 버텼습니다.

지금 막 퇴근하신 분들,
다들 고생하셨어요.
저도 이제 들어갑니다.
```

## 빌드된 APK 받기

- Releases: <https://github.com/skimgh20/Night-radio/releases/latest>
- 직접 링크: <https://github.com/skimgh20/Night-radio/releases/latest/download/night-radio-debug.apk>
- Actions 실행 기록: <https://github.com/skimgh20/Night-radio/actions>

## 설치

1. 폰 브라우저에서 위 APK 링크를 열어 내려받습니다.
2. 파일을 탭하면 "출처를 알 수 없는 앱 설치" 안내가 나옵니다.
   `설정 > 앱 > 특수 액세스 > 알 수 없는 앱 설치`에서 지금 쓰는 브라우저(또는 파일 앱)를 허용합니다.
3. 설치 후 앱을 엽니다. 첫 실행에 기본 대본이 자동으로 들어갑니다.
4. 녹음 버튼을 처음 누르면 마이크 권한을 물어봅니다.

디버그 키로 서명된 빌드라서 Play 스토어 배포용은 아닙니다. 개인 폰에서 쓰는 용도입니다.

## 녹음 파일 위치

`Android/data/com.skimgh20.nightradio/files/Music/recordings/night_radio_YYYYMMDD_HHmmss.m4a`

- 외부 저장소를 못 쓰는 기기에서는 앱 내부 `files/recordings/`에 저장됩니다.
- 앱 안 `녹음 목록`에서 재생 / 공유(다른 앱으로 보내기) / 삭제가 됩니다.

## 소스 구조

```
app/src/main/java/com/skimgh20/nightradio/
  MainActivity.kt   # 프롬프터 스크롤·타이머·녹음·대본 다이얼로그
  ScriptStore.kt    # 대본 모델 + SharedPreferences(JSON) 저장/불러오기
app/src/main/res/
  layout/activity_main.xml, layout/dialog_script_edit.xml
  values/colors.xml, values/themes.xml, values/strings.xml
  drawable/bg_card.xml, bg_badge_idle.xml, bg_badge_live.xml
  xml/file_paths.xml            # FileProvider(공유) 경로
ci/build-apk.yml                # APK 빌드 + Release 업로드 워크플로우(.github/workflows로 옮겨 켜기)
```

## 테스트

```bash
gradle testDebugUnitTest    # Robolectric: 화면 생성·타이머·속도/글자 단계·녹음 토글·대본 저장
```

## 빌드 방법(로컬)

```bash
# JDK 17, Android SDK(platform 34, build-tools 34.0.0) 필요
echo "sdk.dir=/path/to/android-sdk" > local.properties
gradle assembleDebug
# 결과: app/build/outputs/apk/debug/app-debug.apk
```

## 참고

- 운전 중에는 앱을 조작하지 마세요. **주차를 마치고 시동을 끄기 직전**에만 쓰는 앱입니다.
- 녹음은 마이크를 쓰는 동안만 유지됩니다. 화면을 끄거나 앱을 백그라운드로 보내면
  안드로이드 버전에 따라 녹음이 끊길 수 있으니, 녹음 중에는 화면을 켜 두세요.
