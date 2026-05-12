# 2026-05-12 — AccessibilityService 기반 URL 차단 추가

## 문제 상황

DNS VPN 방식(`DnsVpnService`)만으로는 URL 링크 차단이 되지 않는 문제 발생.

## 근본 원인 분석

| 원인 | 설명 |
|------|------|
| **DoH (DNS over HTTPS)** | Chrome 등 현대 브라우저는 UDP:53이 아닌 HTTPS:443으로 DNS 쿼리를 보냄. VPN은 포트 53만 감시하므로 완전히 우회됨. |
| **Android Private DNS (DoT)** | Android 9+ 기기의 Private DNS 설정은 TCP:853을 사용해 마찬가지로 우회. |
| **DNS 캐시** | 이미 접속한 사이트는 IP가 캐시되어 DNS 조회 없이 연결됨. |
| **비-DNS 패킷 처리 버그** | UDP:53 외 패킷을 `output.write(packet)`으로 tun 인터페이스에 되돌려 써서 일반 HTTP/HTTPS 트래픽이 루프됨. |

## 해결 방법: AccessibilityService 병행

브라우저 URL 바의 텍스트를 접근성 API로 직접 읽어 차단 목록과 비교 후 `BlockActivity` 호출.

### 추가된 파일

| 파일 | 역할 |
|------|------|
| `service/SiteBlockAccessibilityService.kt` | 브라우저 URL 감지 & 차단 핵심 로직 |
| `res/xml/accessibility_service_config.xml` | 접근성 서비스 메타 설정 |

### 수정된 파일

| 파일 | 변경 내용 |
|------|-----------|
| `AndroidManifest.xml` | `SiteBlockAccessibilityService` 서비스 등록 |
| `res/layout/fragment_site_list.xml` | 접근성 서비스 토글 스위치(`switchAccessibility`) 추가 |
| `ui/SiteListFragment.kt` | 접근성 서비스 활성 여부 확인 및 설정 화면 연동 |
| `res/values/strings.xml` | 관련 문자열 3개 추가 |

### 지원 브라우저 (URL 바 View ID 기준)

- Chrome (`com.android.chrome`)
- Samsung Internet (`com.sec.android.app.sbrowser`)
- Firefox / Firefox Nightly (`org.mozilla.firefox`, `org.mozilla.fenix`)
- Edge (`com.microsoft.emmx`)
- Brave (`com.brave.browser`)
- Opera (`com.opera.browser`)
- DuckDuckGo (`com.duckduckgo.mobile.android`)

## 작동 방식

```
사용자가 브라우저에서 URL 입력 or 링크 클릭
    → AccessibilityEvent 발생
    → SiteBlockAccessibilityService가 URL 바 텍스트 읽기
    → 도메인 추출 (https://, www. 등 제거)
    → blockedDomains Set과 비교
    → 일치 시 BlockActivity 실행
```

## 한계 및 주의사항

- 사용자가 설정 → 접근성 → AppLocker를 **직접 활성화**해야 함 (앱에서 자동 켤 수 없음)
- 비활성화도 설정 화면에서만 가능
- 브라우저가 URL 바에 View ID를 노출하지 않는 경우(앱 업데이트 등) 감지 실패 가능
- WebView 기반 앱 내 브라우저는 감지 안 됨
