# AppLocker 안드로이드 앱 구현 계획

## 개요

특정 앱이나 사이트를 등록해두면, 해당 앱이 활성화될 때 접속을 차단하는 안드로이드 애플리케이션.

- **앱 차단**: 포그라운드에 차단 대상 앱이 뜨면 차단 화면(BlockActivity)을 보여주고 홈으로 이동
- **사이트 차단**: 로컬 VPN을 통해 DNS 쿼리를 가로채 차단 도메인에 NXDOMAIN 반환
- PIN 보호 없음 (앱 설정에서 토글로 관리)

---

## 기술 스택

| 항목 | 선택 |
|------|------|
| 언어 | Kotlin |
| 최소 SDK | 26 (Android 8.0) |
| 타겟 SDK | 34 |
| 데이터베이스 | Room 2.6.1 + KSP |
| 비동기 | Coroutines + Flow |
| UI | Material Design 3, ViewBinding |
| 앱 차단 감지 | UsageStatsManager (500ms 폴링) |
| 사이트 차단 | VpnService + DNS 패킷 파싱 |

---

## 프로젝트 구조

```
app_locker/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
└── app/
    ├── build.gradle.kts
    └── src/main/
        ├── AndroidManifest.xml
        ├── java/com/helloworld/applocker/
        │   ├── data/
        │   │   ├── BlockedApp.kt          # @Entity: packageName, appName, isEnabled
        │   │   ├── BlockedAppDao.kt       # getAll():Flow, getAllEnabled():List, insert, delete
        │   │   ├── BlockedSite.kt         # @Entity: id, domain
        │   │   ├── BlockedSiteDao.kt      # getAll():Flow, getAllDomains():List, insert, delete
        │   │   └── AppDatabase.kt         # Room 싱글턴
        │   ├── service/
        │   │   ├── AppMonitorService.kt   # Foreground Service, UsageStats 폴링
        │   │   └── DnsVpnService.kt       # VpnService, DNS 패킷 가로채기
        │   ├── receiver/
        │   │   └── BootReceiver.kt        # 재부팅 시 AppMonitorService 재시작
        │   └── ui/
        │       ├── MainActivity.kt        # ViewPager2 + TabLayout + 권한 요청
        │       ├── BlockActivity.kt       # 차단 화면 (홈으로 이동 버튼)
        │       ├── AppListFragment.kt     # 설치 앱 목록 + 토글
        │       └── SiteListFragment.kt    # 도메인 입력 + 목록
        └── res/
            ├── layout/
            │   ├── activity_main.xml
            │   ├── activity_block.xml
            │   ├── fragment_app_list.xml
            │   ├── fragment_site_list.xml
            │   ├── item_app.xml
            │   └── item_site.xml
            ├── values/
            │   ├── strings.xml
            │   ├── colors.xml
            │   └── themes.xml
            └── xml/
                └── network_security_config.xml
```

---

## UI 디자인

### 디자인 원칙
- 스타일: 심플 / 미니멀 (흰 배경, 파란 포인트 컬러)
- 폰트 크기: Material Design 기본 타이포그래피
- 색상 팔레트:
  - Primary: `#2196F3` (파란색)
  - Background: `#FFFFFF` (흰색)
  - Surface: `#F5F5F5` (연회색, 리스트 배경)
  - On-Primary: `#FFFFFF`
  - Error: `#F44336` (삭제 버튼)

---

### 화면 1 — MainActivity (앱 목록 탭)

```
┌─────────────────────────────────┐
│  AppLocker               [서비스 ON/OFF 토글]  │
├─────────────────────────────────┤
│  [ 앱 차단 ]    [ 사이트 차단 ]  │
├─────────────────────────────────┤
│                                 │
│  [앱 아이콘] 카카오톡            ●─┐  │
│             com.kakao.talk      │  │
│  ─────────────────────────────  │
│  [앱 아이콘] 유튜브              ○  │
│             com.google.youtube  │  │
│  ─────────────────────────────  │
│  [앱 아이콘] 인스타그램          ○  │
│             com.instagram.android│  │
│                                 │
│  (스크롤 가능한 목록)            │
└─────────────────────────────────┘
```

- 상단 앱바: 앱 이름 + 우측 서비스 ON/OFF 스위치
- 탭: TabLayout (앱 차단 / 사이트 차단)
- 리스트: 앱 아이콘 + 앱 이름(굵게) + 패키지명(작은 회색) + 토글 스위치
- 구분선: 각 항목 사이 얇은 Divider

---

### 화면 2 — MainActivity (사이트 차단 탭)

```
┌─────────────────────────────────┐
│  AppLocker               [서비스 ON/OFF 토글]  │
├─────────────────────────────────┤
│  [ 앱 차단 ]    [ 사이트 차단 ]  │
├─────────────────────────────────┤
│                                 │
│  ┌────────────────────┐ [추가]  │
│  │ 도메인 입력 (예: youtube.com)│  │
│  └────────────────────┘        │
│                                 │
│  youtube.com              [🗑]  │
│  ─────────────────────────────  │
│  instagram.com            [🗑]  │
│  ─────────────────────────────  │
│                                 │
└─────────────────────────────────┘
```

- 입력창: `TextInputLayout` + 추가 버튼 (파란색)
- 목록: 도메인 텍스트 + 우측 삭제(휴지통) 아이콘 버튼

---

### 화면 3 — BlockActivity (차단 화면)

```
┌─────────────────────────────────┐
│                                 │
│                                 │
│                                 │
│            🎯                   │
│                                 │
│      지금은 집중할 시간          │
│                                 │
│   카카오톡 사용이                │
│   제한되어 있어요                │
│                                 │
│                                 │
│   ┌─────────────────────────┐   │
│   │    홈으로 돌아가기       │   │
│   └─────────────────────────┘   │
│                                 │
└─────────────────────────────────┘
```

- 배경: 흰색 전체화면
- 아이콘: 🎯 (집중 강조 이미지, 파란색 계열)
- 제목: "지금은 집중할 시간" (24sp, 굵게)
- 부제목: "{앱 이름} 사용이 제한되어 있어요" (16sp, 회색)
- 버튼: "홈으로 돌아가기" (파란색 채워진 버튼, 하단 중앙)

---

### 화면 4 — 최초 실행 권한 안내

```
┌─────────────────────────────────┐
│                                 │
│            🔒                   │
│                                 │
│      AppLocker 시작하기         │
│                                 │
│  차단 기능을 사용하려면          │
│  아래 권한이 필요합니다          │
│                                 │
│  ✅ 앱 사용 통계 접근           │
│     [설정으로 이동]             │
│                                 │
│  ✅ 알림 권한                   │
│     (자동 요청)                 │
│                                 │
└─────────────────────────────────┘
```

- 권한이 없을 때 메인 화면 상단에 배너 또는 다이얼로그로 안내

---

## 핵심 컴포넌트 설명

### AppMonitorService — 앱 차단

- `LifecycleService` 기반 포그라운드 서비스
- 500ms 마다 `UsageStatsManager.queryUsageStats()` 호출 (최근 2초 윈도우)
- 포그라운드 앱이 차단 목록에 있으면 `BlockActivity`를 `FLAG_ACTIVITY_NEW_TASK`로 실행
- 차단 목록은 5초마다 Room DB에서 갱신 (`@Volatile Set<String>`)
- 같은 앱을 1초 이내에 중복 차단하지 않도록 cooldown 처리

### DnsVpnService — 사이트 차단

VPN 설정:
```
주소: 10.0.0.1/24
라우팅: 0.0.0.0/0 (전체 트래픽)
DNS: 10.0.0.2 (가상 DNS)
```

패킷 처리 흐름:
1. TUN fd에서 IPv4 패킷 읽기
2. `protocol=UDP && dstPort=53` 인 경우만 처리
3. DNS 쿼리에서 도메인 파싱
4. 차단 도메인 → NXDOMAIN 응답 생성 후 TUN에 쓰기
5. 허용 도메인 → `protect(socket)`으로 VPN 우회 소켓 생성, `8.8.8.8:53` 포워딩 후 응답 릴레이
6. DNS가 아닌 패킷 → 그대로 통과

### BlockActivity — 차단 화면

- 전체화면 불투명 테마
- 차단된 앱 이름 표시 (Intent extra 수신)
- "홈으로 돌아가기" 버튼: `ACTION_MAIN + CATEGORY_HOME` 실행
- `onBackPressed()` 오버라이드: 뒤로가기 시 홈으로 이동 (차단 앱 복귀 불가)

### MainActivity — 메인 UI

**탭 1 - 앱 차단**
- `PackageManager`로 실행 가능한 앱 목록 조회
- 각 앱에 `SwitchCompat` 토글 → Room DB insert/delete
- Flow로 차단 상태 실시간 반영

**탭 2 - 사이트 차단**
- 도메인 입력 후 추가 (스킴 자동 제거)
- 목록에서 삭제 가능

**권한 처리**
| 권한 | 처리 방법 |
|------|-----------|
| `PACKAGE_USAGE_STATS` | `AppOpsManager` 확인 → 없으면 설정으로 이동 |
| `POST_NOTIFICATIONS` | `requestPermissions()` (API 33+) |
| VPN 권한 | `VpnService.prepare()` → OS 다이얼로그 |

---

## 필요 권한 (AndroidManifest.xml)

```xml
PACKAGE_USAGE_STATS       <!-- 포그라운드 앱 감지 -->
FOREGROUND_SERVICE        <!-- 모니터링 서비스 -->
FOREGROUND_SERVICE_DATA_SYNC
INTERNET                  <!-- VPN DNS 포워딩 -->
QUERY_ALL_PACKAGES        <!-- 설치 앱 목록 조회 -->
RECEIVE_BOOT_COMPLETED    <!-- 재부팅 후 자동 시작 -->
POST_NOTIFICATIONS        <!-- 서비스 알림 (Android 13+) -->
BIND_VPN_SERVICE          <!-- VPN 서비스 -->
```

---

## 사용자 권한 획득 흐름

```
앱 최초 실행
  ├── 사용 통계 접근 권한 없음 → 설정 이동 안내 다이얼로그 표시
  ├── 알림 권한 요청 (Android 13+)
  └── 앱 차단 서비스 시작 가능

사이트 차단 활성화
  └── VPN 연결 허용 다이얼로그 (OS 제공) → 허용 시 DnsVpnService 시작
```

---

## 검증 시나리오

1. **앱 차단**: 계산기 앱 차단 등록 → 실행 시 차단 화면 표시 → 홈 이동 확인
2. **사이트 차단**: `youtube.com` 등록 → 브라우저 접속 차단 확인, `google.com` 정상 접속 확인
3. **재부팅 유지**: 차단 활성화 → 재부팅 → 서비스 자동 재시작 확인
4. **뒤로가기 방지**: BlockActivity에서 뒤로가기 → 차단 앱이 아닌 홈으로 이동 확인
