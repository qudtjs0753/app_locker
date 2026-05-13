# 2026-05-13 — 앱 목록 검색 성능 개선

## 이유

앱 목록 화면에서 검색 시 반응이 느린 문제가 있었음.
원인을 분석한 결과 아래 세 가지 병목이 확인됨:

1. `PackageManager` API(앱 이름·아이콘 로딩)를 메인 스레드에서 반복 호출 → UI 블로킹
2. 검색어 입력마다 즉시 필터링 실행 → 불필요한 연산 낭비
3. `notifyDataSetChanged()`로 목록 전체를 매번 다시 그림 → 불필요한 렌더링

## 수정된 파일

| 파일 | 변경 내용 |
|------|-----------|
| `ui/AppListFragment.kt` | IO 스레드 분리, 앱 정보 캐싱, 디바운스, DiffUtil 적용 |

---

## 개선 1 — IO 스레드 분리 + 앱 정보 캐싱

### 문제

```kotlin
// 개선 전 — 모두 메인(UI) 스레드에서 실행
val installedApps = pm.getInstalledApplications(0)
    .filter { pm.getLaunchIntentForPackage(it.packageName) != null }  // 앱마다 바인더 IPC
    .sortedBy { pm.getApplicationLabel(it).toString() }              // 앱마다 라벨 조회

// onBindViewHolder — 스크롤마다 반복 호출
holder.binding.ivAppIcon.setImageDrawable(pm.getApplicationIcon(app))  // 매번 디스크 I/O
holder.binding.tvAppName.text = pm.getApplicationLabel(app)            // 매번 PM 조회

// filter — 검색마다 반복 호출
apps.filter { pm.getApplicationLabel(it).toString().lowercase().contains(lower) }
```

`getInstalledApplications`, `getLaunchIntentForPackage`, `getApplicationIcon` 등은
내부적으로 바인더 IPC(프로세스 간 통신) 또는 디스크 I/O를 수행한다.
이를 메인 스레드에서 실행하면 그 동안 UI 렌더링이 완전히 멈춘다.
또한 스크롤·검색 시마다 동일한 정보를 반복 요청하므로 불필요한 비용이 계속 발생한다.

### 해결

앱 이름·아이콘을 미리 담아두는 `AppInfo` 데이터 클래스를 추가하고,
앱 목록 로딩 전체를 `Dispatchers.IO`(백그라운드 스레드)에서 한 번만 실행한다.

```kotlin
// 앱 정보를 한 번만 가져와 저장하는 캐시 역할의 데이터 클래스
data class AppInfo(
    val packageName: String,
    val label: String,      // 미리 저장 — 이후 PM 재호출 불필요
    val icon: Drawable,     // 미리 저장 — 이후 PM 재호출 불필요
    val info: ApplicationInfo
)

// IO 스레드에서 한 번만 실행
lifecycleScope.launch {
    val apps = withContext(Dispatchers.IO) {
        pm.getInstalledApplications(0)
            .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
            .filter { it.packageName != context.packageName }
            .map { info ->
                AppInfo(
                    packageName = info.packageName,
                    label = pm.getApplicationLabel(info).toString(),
                    icon = pm.getApplicationIcon(info),
                    info = info
                )
            }
            .sortedBy { it.label }
    }
    adapter.submitApps(apps)  // 완료 후 메인 스레드로 복귀해 UI 업데이트
}

// onBindViewHolder — PM 호출 없이 캐싱된 값 사용
holder.binding.ivAppIcon.setImageDrawable(app.icon)
holder.binding.tvAppName.text = app.label

// filter — PM 호출 없이 캐싱된 label로 비교
allApps.filter { it.label.lowercase().contains(lower) }
```

`withContext(Dispatchers.IO)`는 Java의 `CompletableFuture.supplyAsync()`와 유사하다.
백그라운드에서 작업이 완료될 때까지 기다렸다가 결과를 메인 스레드로 돌려준다.

---

## 개선 2 — 디바운스(debounce)

### 문제

```kotlin
// 개선 전 — 키 입력마다 즉시 filter() 실행
override fun afterTextChanged(s: Editable?) {
    adapter.filter(s?.toString() ?: "", pm)
}
```

"카카오"를 타이핑하면 ㅋ, ㅏ, ㅋ, ㅏ, ㅇ, ㅗ 입력마다 필터링이 6번 실행된다.
최종 결과는 마지막 1번만 의미 있으므로 중간 5번은 낭비다.

### 해결

`MutableStateFlow`에 검색어를 흘려보내고, `debounce(50)`으로 마지막 입력 후
50ms 동안 추가 입력이 없을 때만 필터링을 실행한다.

```kotlin
// Fragment 멤버 변수
private val searchQuery = MutableStateFlow("")

// TextWatcher — filter() 직접 호출 대신 Flow에 값만 전달
override fun afterTextChanged(s: Editable?) {
    searchQuery.value = s?.toString() ?: ""
}

// 50ms 디바운스 후 필터링
lifecycleScope.launch {
    searchQuery
        .debounce(50)  // 마지막 입력 후 50ms 안에 추가 입력이 없으면 실행
        .collectLatest { query ->
            adapter.filter(query)
        }
}
```

`debounce`는 Java의 `ScheduledFuture`를 입력마다 `cancel()` + `schedule()`하는 패턴과 동일하다.
타이머 값은 처음 300ms로 시작했으나 반응이 너무 느리다는 피드백으로 50ms로 조정.

---

## 개선 3 — DiffUtil (ListAdapter)

### 문제

```kotlin
// 개선 전 — 검색어 변경·차단 상태 변경 시 항상 전체 목록을 다시 그림
fun filter(...) {
    filteredApps = ...
    notifyDataSetChanged()  // 100개 앱이면 100개 전부 rebind
}

fun updateBlockedSet(...) {
    blockedSet = newSet
    notifyDataSetChanged()  // 스위치 1개 바뀌었는데 전체 rebind
}
```

`notifyDataSetChanged()`는 RecyclerView에게 "모든 아이템이 바뀌었다"고 알린다.
실제로는 일부만 바뀌었더라도 화면에 보이는 모든 아이템을 다시 bind하고,
추가·삭제 애니메이션도 동작하지 않는다.

### 해결

`RecyclerView.Adapter` 대신 DiffUtil이 내장된 `ListAdapter`를 상속하고,
두 아이템을 비교하는 기준(`DIFF_CALLBACK`)을 정의한다.

```kotlin
class AppAdapter(...) : ListAdapter<AppInfo, AppAdapter.ViewHolder>(DIFF_CALLBACK) {

    companion object {
        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<AppInfo>() {
            // "같은 앱인가" 판별 — DB의 PK 비교와 동일한 개념
            override fun areItemsTheSame(oldItem: AppInfo, newItem: AppInfo) =
                oldItem.packageName == newItem.packageName

            // "표시 내용이 바뀌었는가" 판별 — data class의 equals()가 자동 처리
            override fun areContentsTheSame(oldItem: AppInfo, newItem: AppInfo) =
                oldItem == newItem
        }
    }

    fun filter(query: String) {
        val filtered = ...
        submitList(filtered)  // notifyDataSetChanged() 대신 사용
    }

    fun updateBlockedSet(newSet: Set<String>) {
        blockedSet = newSet
        submitList(currentList.toList())
    }
}
```

`submitList()`를 호출하면 DiffUtil이 백그라운드에서 이전·새 리스트를 비교하고,
실제로 바뀐 아이템만 업데이트한다. 추가·삭제 시 자연스러운 애니메이션도 자동 적용된다.

`areItemsTheSame`과 `areContentsTheSame`의 차이:
- `areItemsTheSame(a, b) == true` → 같은 앱이지만 내용이 바뀌었을 수 있음 (차단 상태 변경 등)
- `areContentsTheSame(a, b) == true` → 내용까지 동일 → 업데이트 불필요, rebind 생략

```
개선 전: notifyDataSetChanged() → 100개 전부 rebind
개선 후: submitList()           → 실제 변경된 N개만 rebind
```
