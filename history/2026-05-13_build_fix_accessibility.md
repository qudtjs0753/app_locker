# 2026-05-13 — SiteListFragment 컴파일 에러 수정

## 에러

```
org.gradle.api.tasks.TaskExecutionException: Execution failed for task ':app:compileDebugKotlin'
Caused by: org.jetbrains.kotlin.gradle.tasks.CompilationErrorException: Compilation error.
```

## 원인

`SiteListFragment.kt`에 두 가지 컴파일 에러가 있었음.

### 1. `R` import 누락

`getString(R.string.accessibility_permission_needed)` 사용 시 `R` 클래스를 명시적으로 import하지 않음.

```kotlin
// 누락된 import
import com.kbs.applocker.R
```

### 2. Nullable `AccessibilityManager` null 체크 누락

`getSystemService(AccessibilityManager::class.java)`는 `AccessibilityManager?` (nullable)을 반환하는데,
null 체크 없이 바로 `.getEnabledAccessibilityServiceList()`를 호출.

```kotlin
// 수정 전 (컴파일 에러)
val am = requireContext().getSystemService(AccessibilityManager::class.java)
val enabledServices = am.getEnabledAccessibilityServiceList(...)

// 수정 후
val am = requireContext().getSystemService(AccessibilityManager::class.java)
    ?: return false
val enabledServices = am.getEnabledAccessibilityServiceList(...)
```

## 수정 내용

| 파일 | 변경 내용 |
|------|-----------|
| `ui/SiteListFragment.kt` | `import com.kbs.applocker.R` 추가, `AccessibilityManager?` null-safe 처리(`?: return false`) |

## 교훈

- 안드로이드의 `getSystemService(Class<T>)`는 항상 nullable(`T?`)을 반환함. 코틀린에서는 null 체크 없이 호출하면 컴파일 에러.
- `R` 클래스는 같은 패키지가 아니면 명시적 import 필요. ViewBinding만 쓰다가 `R.string.*`를 처음 추가할 때 놓치기 쉬움.
