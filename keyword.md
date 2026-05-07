# 학습 키워드 정리

## 코틀린 기초

| 키워드 | 설명 |
|--------|------|
| `data class` | equals/hashCode/toString/copy 자동 생성 |
| `val` / `var` | 불변 / 가변 변수 |
| `companion object` | Java의 `static` 블록 |
| `?:` Elvis 연산자 | null이면 오른쪽 값 사용 |
| `?.` null 안전 호출 | 앞이 null이면 뒤를 실행하지 않고 null 반환. Java의 `if (x != null) x.method()` 축약형 |
| `also { it }` | 객체에 부가 작업 후 그대로 반환 |
| `@Volatile` | 멀티스레드 환경에서 변수 최신값 보장 |
| `this@클래스명` | 코루틴/람다 블록 안에서 바깥 클래스의 this를 명시적으로 참조. Java의 `OuterClass.this`와 동일 |
| `maxByOrNull { it.필드 }` | 리스트에서 특정 필드 기준 최댓값 항목 반환. 없으면 null |
| import 대소문자 규칙 | 클래스 → PascalCase (`Intent`, `Context`), 함수/프로퍼티 → camelCase (`delay`, `launch`, `lifecycleScope`) |

---

## Room (로컬 DB)

| 키워드 | 설명 |
|--------|------|
| `@Entity` | 클래스를 DB 테이블로 매핑 |
| `@PrimaryKey` | 고유 식별자 지정 |
| `@PrimaryKey(autoGenerate = true)` | DB가 ID 자동 부여 |
| `@Dao` | DB 쿼리 인터페이스 |
| `@Query` | 커스텀 SQL 선언 |
| `@Insert(onConflict = OnConflictStrategy.REPLACE)` | 없으면 삽입, 있으면 덮어쓰기 |
| `@Delete` | PrimaryKey 기준 자동 삭제 |
| `@Database` | DB 진입점, 테이블 목록 선언 |
| `RoomDatabase` | Room DB 추상 클래스 |

---

## 코루틴 / 비동기

| 키워드 | 설명 |
|--------|------|
| `suspend fun` | 백그라운드에서 실행되는 함수 |
| `Flow<T>` | DB 변경 시 자동으로 새 데이터를 흘려보내는 스트림 |
| `collect {}` | Flow 구독 (값 받아서 처리) |

---

## 패턴

| 키워드 | 설명 |
|--------|------|
| 싱글톤 패턴 | 인스턴스를 앱 전체에서 하나만 유지 |
| `synchronized(this)` | 멀티스레드 중복 생성 방지 |

---

## 안드로이드 컴포넌트

| 키워드 | 설명 |
|--------|------|
| `Activity` | 화면 하나 (사용자가 보고 터치하는 UI) |
| `Service` | 화면 없이 백그라운드에서 실행되는 작업 |
| `Receiver` (BroadcastReceiver) | OS/앱 이벤트를 수신해 처리 (Spring `@EventListener`와 유사) |
| 포그라운드 서비스 | 알림창에 표시되며 OS가 함부로 죽이지 않는 서비스 |
| `START_STICKY` | 서비스가 죽으면 OS가 자동 재시작 |
