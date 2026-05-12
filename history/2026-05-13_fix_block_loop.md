# 2026-05-13 — 차단 후 Chrome 재접근 시 무한 루프 수정

## 문제 상황

youtube.com 차단 후 Chrome으로 돌아오면 URL 바에 `youtube.com`이 그대로 남아있어
AccessibilityService가 재감지 → BlockActivity 재실행 → 홈 이동 → Chrome 재접근 → 무한 반복.

## 원인

AccessibilityService는 매 이벤트마다 URL 바를 읽는데, 사용자가 Chrome으로 돌아와도
이전 URL이 URL 바에 잔류해 있어 동일 도메인을 계속 차단 트리거함.

## 해결 방법

`SiteBlockAccessibilityService`에 **쿨다운(5초)** 추가.

- 동일 도메인을 차단한 뒤 5초 이내에 같은 도메인이 재감지되면 무시
- 다른 도메인(차단 대상 아님)으로 이동하면 쿨다운 즉시 초기화

```kotlin
private var lastBlockedDomain: String? = null
private var lastBlockedTime: Long = 0
private val BLOCK_COOLDOWN_MS = 5_000L

// 차단 직전 체크
val now = System.currentTimeMillis()
if (domain == lastBlockedDomain && now - lastBlockedTime < BLOCK_COOLDOWN_MS) return
lastBlockedDomain = domain
lastBlockedTime = now
```

## 수정 파일

| 파일 | 변경 내용 |
|------|-----------|
| `service/SiteBlockAccessibilityService.kt` | 쿨다운 필드 3개 추가, 차단 전 쿨다운 체크, 비차단 URL 진입 시 쿨다운 초기화 |

## 동작 흐름 (수정 후)

```
youtube.com 감지 → 차단 + lastBlockedDomain="youtube.com" 기록
→ 홈으로 이동 → Chrome 재접근 → URL 바에 youtube.com 잔류
→ 5초 이내 재감지 → 쿨다운 중이므로 무시 (튕기지 않음)
→ 사용자가 주소 바 수정하거나 다른 탭으로 이동하면 정상 작동
```
