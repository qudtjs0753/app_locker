# 2026-05-13 — 차단 쿨다운 5초 → 10초로 조정

## 변경 내용

`SiteBlockAccessibilityService.kt`의 `BLOCK_COOLDOWN_MS`를 `5_000L`에서 `10_000L`로 수동 조정.

```kotlin
// 변경 전
private val BLOCK_COOLDOWN_MS = 5_000L

// 변경 후
private val BLOCK_COOLDOWN_MS = 10_000L
```

## 이유

5초 쿨다운으로는 Chrome 재접근 후 차단된 URL 탭을 닫거나 주소를 바꾸기에 시간이 부족했음.
10초로 늘려 사용자가 여유 있게 탭을 정리할 수 있도록 개선.
