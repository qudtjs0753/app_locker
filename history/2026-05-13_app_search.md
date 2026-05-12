# 2026-05-13 — 앱 차단 목록 이름 검색 기능 추가

## 이유

설치된 앱이 많을 경우 스크롤로 찾기 불편하여, 앱 이름으로 검색할 수 있는 기능 추가.

## 추가/수정된 파일

| 파일 | 변경 내용 |
|------|-----------|
| `res/layout/fragment_app_list.xml` | 상단에 검색창(`etSearch`) + 돋보기 아이콘 추가 |
| `res/drawable/ic_search.xml` | 돋보기 아이콘 벡터 드로어블 추가 |
| `res/values/strings.xml` | `search_app_hint` 문자열 추가 |
| `ui/AppListFragment.kt` | `TextWatcher`로 검색어 입력 시 실시간 필터링 적용 |

## 핵심 구현

`AppAdapter`에 `filteredApps` 리스트를 별도로 유지하고, `filter()` 메서드에서 `PackageManager.getApplicationLabel()`로 앱 이름을 가져와 대소문자 무시 부분 일치 검색:

```kotlin
fun filter(query: String, pm: PackageManager) {
    filteredApps = if (query.isBlank()) {
        apps
    } else {
        val lower = query.lowercase()
        apps.filter { app ->
            pm.getApplicationLabel(app).toString().lowercase().contains(lower)
        }
    }
    notifyDataSetChanged()
}
```

`TextWatcher.afterTextChanged()`에서 매 입력마다 `filter()` 호출 → 실시간 반영.
