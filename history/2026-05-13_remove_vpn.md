# 2026-05-13 — DNS VPN 차단 기능 제거

## 이유

DNS VPN 방식(`DnsVpnService`)은 DoH, Private DNS 등으로 인해 실제로 차단 기능을 하지 못함이 확인됨.
AccessibilityService 방식으로 대체 완료되어 VPN 코드 전체 제거.

## 제거된 파일

| 파일 | 내용 |
|------|------|
| `service/DnsVpnService.kt` | DNS 패킷 가로채기 VPN 서비스 전체 삭제 |

## 수정된 파일

| 파일 | 변경 내용 |
|------|-----------|
| `AndroidManifest.xml` | `DnsVpnService` 서비스 선언 제거, `INTERNET` 권한 제거 |
| `ui/SiteListFragment.kt` | VPN 관련 import 6개 제거, `vpnPermissionLauncher` 제거, `switchVpn` 리스너 제거, `startVpnService()` 메서드 제거 |
| `res/layout/fragment_site_list.xml` | VPN 토글 스위치(`switchVpn`) LinearLayout 제거 |
| `res/values/strings.xml` | `vpn_label` 문자열 제거 |

## 현재 사이트 차단 방식

AccessibilityService(`SiteBlockAccessibilityService`)만 사용.
브라우저 URL 바를 실시간 감지하여 차단 목록과 비교 후 BlockActivity 호출.
