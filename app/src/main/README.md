# AppLocker — Android Handoff (완전판)

이 폴더는 **그대로 안드로이드 프로젝트에 복붙**하면 빌드 가능한 모든 파일을 담고 있습니다. 폰트 OTF, 아이콘, 런처 아이콘, 차단/스플래시 레이아웃, 코틀린 코드까지 전부 포함됩니다.

## 빠른 적용 (3단계)

### 1단계 — 폴더 통째로 복사
- `android_handoff/res/` → `app/src/main/res/` (덮어쓰기 모두 허용)
- `android_handoff/java/` → `app/src/main/java/`
- `android_handoff/build.gradle.kts` → `app/build.gradle.kts` (덮어쓰기)

### 2단계 — AndroidManifest.xml 활동 항목 교체
`android_handoff/AndroidManifest.activities.xml`을 열고 그 안의 3개 `<activity>` 항목을 기존 매니페스트의 `<application>` 블록 안에 있는 활동 항목들과 교체. (서비스, 리시버 등 다른 항목은 그대로 두기.)

### 3단계 — Sync & Run
- Android Studio: **File → Sync Project with Gradle Files**
- Run

---

## 코드 수정 두 군데

### `MainActivity.kt`
기존 `TabLayoutMediator(...).attach()` 코드를 다음으로 교체:
```kotlin
binding.segmented.setTabs(listOf(
    getString(R.string.tab_apps),
    getString(R.string.tab_sites),
))
binding.segmented.attachTo(binding.viewPager)
```
그리고 `import com.google.android.material.tabs.TabLayoutMediator` 줄 삭제.

### `AppMonitorService.kt`
`BlockActivity`를 띄우는 부분을 `android_handoff/java/com/kbs/applocker/service/AppMonitorService.snippet.kt`의 코드로 교체. 차단된 앱 이름이 차단 화면에 표시됩니다.

---

## 포함된 파일 전체 목록

### Gradle
| 파일 | |
|---|---|
| `build.gradle.kts` | core-splashscreen 의존성 포함된 전체 파일 |

### `res/font/` (Pretendard OTF — SIL OFL 1.1)
| 파일 |
|---|
| `pretendard_regular.otf` (1.5MB) |
| `pretendard_medium.otf` (1.5MB) |
| `pretendard_bold.otf` (1.5MB) |
| `pretendard.xml` — font family |

### `res/values/`
| 파일 | |
|---|---|
| `colors.xml` | 브랜드 색 토큰 |
| `themes.xml` | 테마 + 컴포넌트 스타일 |
| `strings.xml` | 차단 화면 문구 포함 |

### `res/color/`
| 파일 | |
|---|---|
| `switch_thumb.xml` | 스위치 thumb |
| `switch_track.xml` | 스위치 track |
| `segmented_text.xml` | 캡슐 탭 텍스트 |

### `res/drawable/`
| 파일 | |
|---|---|
| `ic_target.xml` | 차단 화면 메인 아이콘 |
| `ic_home.xml` | 홈 버튼 아이콘 |
| `ic_lock.xml` | 메인 헤더 자물쇠 |
| `ic_splash_lock.xml` | 스플래시 아이콘 |
| `ic_launcher_foreground.xml` | 런처 아이콘 foreground |
| `segmented_track.xml` | 캡슐 탭 트랙 |
| `segmented_thumb.xml` | 캡슐 탭 indicator |

### `res/mipmap-anydpi-v26/`
| 파일 | |
|---|---|
| `ic_launcher.xml` | 적응형 런처 아이콘 |
| `ic_launcher_round.xml` | 적응형 런처 아이콘 (원형) |

### `res/layout/`
| 파일 | |
|---|---|
| `activity_main.xml` | 자물쇠 마크 + 캡슐 탭 |
| `activity_block.xml` | "지금은 집중할 시간" 차단 화면 |

### `java/com/kbs/applocker/ui/`
| 파일 | |
|---|---|
| `SplashActivity.kt` | 콜드 스타트 진입점 (신규) |
| `BlockActivity.kt` | 차단 화면 로직 |
| `widget/SegmentedTabs.kt` | 캡슐 탭 커스텀 뷰 (신규) |

### `java/com/kbs/applocker/service/`
| 파일 | |
|---|---|
| `AppMonitorService.snippet.kt` | 기존 서비스에 적용할 패치 스니펫 |

### `AndroidManifest.activities.xml`
교체할 `<activity>` 항목 3개 (Splash / Main / Block).

---

## 기존 launcher 아이콘 (`res/mipmap-*/`) 정리

기존 프로젝트의 `mipmap-mdpi/`, `mipmap-hdpi/`, `mipmap-xhdpi/`, `mipmap-xxhdpi/`, `mipmap-xxxhdpi/`에 있는 PNG 런처 아이콘들은 그대로 두면 됩니다 — 안드로이드 8.0(API 26)+ 단말은 자동으로 `mipmap-anydpi-v26/ic_launcher.xml`을 우선 사용하고, 그 이전 단말만 PNG로 폴백합니다. 원하면 PNG들 삭제해도 OK.

## 라이선스
- Pretendard: SIL Open Font License 1.1
- Material Symbols (아이콘): Apache License 2.0
