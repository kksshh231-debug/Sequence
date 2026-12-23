# 시퀀스 (Sequence) v0.6.3

오프라인에서 쓰는 한국형 교대근무 달력·알람 앱입니다. 패키지 `com.sooma.sequence`, Android 8.0 이상.

## 기능
- 교대 프리셋 8종(기아·현대 2교대, 4조 2교대 2종, 3조 2교대 2종, 4조 3교대, 3조 1교대, 간호사 3교대) → 조·기준일 선택으로 1년 치 생성
- 붓으로 특근·연차·유급휴무 등 예외 칠하기 (프리셋을 다시 적용해도 유지)
- 2026~2027년 공휴일 표시
- 근무 태그별 알람 분기 (휴무·연차·공휴일은 기본 꺼짐, 설정에서 켤 수 있음)
- `.ics` 내보내기 (이번 달부터 1년)

근무 시간은 예시 기본값이므로 사업장에 맞게 **근무** 탭에서 고쳐 쓰세요.

## 0.6.3

- `추가 +` 알약을 달력 아래 전용 행으로 분리해 마지막 주를 가리지 않음

## 0.6.2

- 월간 달력을 화면 끝까지 채우고 `추가 +` 알약을 하단에 붙임

## 0.6.1

- 새 앱 아이콘(3D 글래스 달력)

## 0.6.0

- 풀스크린 달력: 하단 탭 제거, 한 줄 헤더, `≡` 서랍(보기 전환·근무·프리셋·설정·캘린더 표시), 좌우 밀어 이동

## 0.5.5

- 구글 등 시스템 캘린더에 일정 저장·수정·삭제(안드로이드 계정 동기화로 웹까지 반영)

## 0.5.4

- 월간 칸의 날짜·음력·근무 알약·일정 막대 간격 조정

## 0.5.3

- 새 일정 화면을 별도 창 대신 앱 화면 안에 표시해 "취소 | 저장"이 내비게이션 바에 가려지지 않도록 수정

## 0.5.2

- 새 일정 화면의 "취소 | 저장"이 내비게이션 바에 가려지던 문제 수정

## 0.5.1

- 달력 상단을 2줄로 압축, 월간 달력을 한 화면에 표시

## 0.5.0

- AMOLED 블랙 테마, 차분한 월간 칸(컬러 블록 선택 가능), 일요일/월요일 주 시작, 음력 표시
- 여러 날 일정 연속 막대, 갤럭시 캘린더형 새 일정 화면(장소·알림·반복), DB 3→4(칸 추가만)

## 0.4.0

- 시스템 캘린더(구글·삼성·네이버 등) 일정 표시(읽기 전용, 기본 꺼짐), 일정 검색
- 교대근무를 시스템 캘린더로 복사(선택 사항, `WRITE_CALENDAR`)

## 0.3.0

- 연간(12개월) 보기, 1년/2년 채우기, 날짜별 개인 일정(기기 안에만 저장)
- 프리셋 선택 필드 `defaultReferenceDate` (`yyyy-MM-dd`, A조 1일차)

## 프리셋 받기·가져오기

- **최신 프리셋 받기**: 이 저장소 main의 `korean_shift_presets.json`을 HTTPS로 한 번 내려받습니다. 앱은 버튼을 눌렀을 때만 네트워크를 사용합니다.
- **JSON 가져오기**: UTF-8 `.json` 파일(512KB 이하). 프리셋 객체 하나 또는 `{"presets":[...]}`.
- 병합 순서: 내장 ← 원격 캐시 ← 가져온 파일 (같은 `id`는 뒤쪽이 우선).
- 이미 만든 근무표는 자동으로 바뀌지 않으므로 프리셋을 다시 적용하세요. 앱에 이미 생성된 근무 유형의 시간·색은 그대로 유지됩니다.

## 프리셋·공휴일 데이터
- `app/src/main/assets/presets/korean_shift_presets.json` — 필드: `id, companyOrCategory, name, cycleDays, sequence, teamOffsets, defaultTimes, labels, colorHex`.
  근무 코드는 `D` 주간, `E` 오후, `N` 야간, `S` 당직, `B` 비번, `O` 휴무.
- `app/src/main/assets/holidays/kr_holidays_2026_2027.json` — 임시공휴일이 지정되면 갱신해야 합니다.

## 빌드
JDK 17, Android SDK 36.

```bash
./gradlew :app:testReleaseUnitTest :app:assembleRelease
```

GitHub Actions(`Build APK`)가 APK와 sha256을 아티팩트로 올립니다. 서명 시크릿
`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`가 없으면 임시 키로 서명하므로,
기존 설치 위에 업데이트할 수 없습니다(삭제 후 설치해야 하며 데이터가 지워집니다).

## v0.2.0 예정 (웨이크미 이식)
`alarm/AlarmOverlay.kt`(상단 알약 오버레이·이어폰 더블탭 종료), `alarm/PreNotifier.kt`(미리알림).

## 라이선스·저작권
[ShiftMaster](https://github.com/Sermega5/Shiftmaster)를 2026년 12월에 수정한 파생 저작물이며
**GPL-3.0** ([LICENSE](LICENSE))으로 배포합니다.

Copyright (C) 2026 ShiftMaster y colaboradores.
수정 부분 Copyright (C) 2026 Sequence contributors.

프리셋 JSON 구조는 [MyShiftPlan/shift-patterns](https://github.com/MyShiftPlan/shift-patterns)(CC BY 4.0)를 참고했습니다.
