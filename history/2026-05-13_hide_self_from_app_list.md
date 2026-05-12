# 2026-05-13 — 앱 차단 목록에서 AppLocker 자신 숨기기

## 이유

앱 차단 목록에 AppLocker 자체가 표시되어, 사용자가 실수로 차단할 수 있는 문제 수정.

## 수정된 파일

| 파일 | 변경 내용 |
|------|-----------|
| `ui/AppListFragment.kt` | 앱 목록 필터에 `it.packageName != requireContext().packageName` 조건 추가 |

## 변경 내용

```kotlin
// 변경 전
.filter { pm.getLaunchIntentForPackage(it.packageName) != null }

// 변경 후
.filter { pm.getLaunchIntentForPackage(it.packageName) != null }
.filter { it.packageName != requireContext().packageName }
```

`requireContext().packageName`은 현재 앱의 패키지명(`com.kbs.applocker`)을 반환하므로, 자기 자신을 목록에서 제외한다.
