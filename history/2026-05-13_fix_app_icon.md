# 2026-05-13 — 앱 아이콘 미적용 문제 수정

## 이유

앱 아이콘이 커스텀 디자인(시계+자물쇠)으로 바뀌지 않고 기본 안드로이드 아이콘으로 계속 표시됨.

## 원인

`AndroidManifest.xml`의 `<application>` 태그에 `android:icon` 속성이 없었음.
이 속성이 없으면 Android가 기본 아이콘을 사용한다.

## 수정된 파일

| 파일 | 변경 내용 |
|------|-----------|
| `AndroidManifest.xml` | `<application>` 태그에 `android:icon`, `android:roundIcon` 속성 추가 |

## 변경 내용

```xml
<!-- 변경 전 -->
<application
    android:allowBackup="true"
    android:label="@string/app_name"
    ...>

<!-- 변경 후 -->
<application
    android:allowBackup="true"
    android:icon="@mipmap/ic_launcher"
    android:roundIcon="@mipmap/ic_launcher_round"
    android:label="@string/app_name"
    ...>
```

## 참고

아이콘 변경 후에는 기존 앱을 삭제하고 재설치해야 런처에서 새 아이콘이 반영된다.
