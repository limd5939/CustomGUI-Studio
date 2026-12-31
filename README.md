# Custom GUI Studio

Minecraft 1.20.1용 Forge/Mohist GUI 편집기 및 런타임 코어.

현재 기준 버전: **v1.0.0 — Stable Release**

## 1.0.0 주요 기능
- 개인 월드 및 서버별 GUI/미디어 작업 공간 분리
- 같은 서버 관리자 간 공유 원본 편집 및 저장 충돌 보호
- 상품 슬롯과 스크롤 카탈로그 직접/Shift 일괄 거래, 사용자 설정 툴팁
- PNG/GIF/MP4, 레이어, 스크롤, 반응형 레이아웃, 애니메이션, 공유 ZIP

RC2에서 사용자가 확인한 동작을 유지한 버전입니다. `TEST.bat` 독립 회귀 테스트 23개. 코어 JAR은 직접 빌드해야 하며 실제 서버 적용 전 백업과 재검증을 권장합니다.

## 빌드
- JDK 17
- Windows: `BUILD.bat`
- Gradle: `./gradlew build` 및 `./gradlew exportModJar`
- 코어 JAR: `OUTPUT/customgui-1.0.0.jar` (빌드 후 생성)

서버와 클라이언트에 같은 코어 버전을 사용합니다. 선택 애드온은 `OUTPUT/`에 포함되어 있으며 서버의 plugins 폴더에 설치합니다.

## 개발 문서
- [시작 안내](START-HERE.txt)
- [개발자 가이드](DEVELOPER-GUIDE-KO.md)
- [API 및 애드온 구조](ADDON-MODULES-KO.txt)
- [1.0.0 사용자 가이드](GUIDE-1.0.0-KO.txt)
- [1.0.0 변경 내역](UPDATE-1.0.0-KO.txt)
- [저장 공간 분리 및 공동 작업](UPDATE-1.0.0-rc2-KO.txt)

## 프로젝트 구조
- `src/`: Forge 코어 소스 및 리소스
- `ADDONS/`: 선택 애드온 및 SDK
- `EXAMPLE-API/`: API 예제
- 공유 ZIP 가져오기/내보내기 지원 (예제 파일은 코어에 미포함)
- `TOOLS/`: 아이콘 생성 스크립트
- `OUTPUT/`: 포함된 선택 애드온 및 빌드 출력

프로젝트의 라이선스 및 크레딧은 `LICENSE.txt`, `CREDITS.txt`에 유지합니다.
