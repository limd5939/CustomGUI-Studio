# Custom GUI Studio

Minecraft 1.20.1용 Forge/Mohist GUI 편집기 및 런타임 코어.

현재 기준 버전: **v0.9.9.6.1 — Manager Thumbnail / Design Clipboard - Compile Fix**

## 빌드
- JDK 17
- Windows: `BUILD.bat`
- Gradle: `./gradlew build` 및 `./gradlew exportModJar`
- 코어 JAR: `OUTPUT/customgui-0.9.9.6.1.jar` (빌드 후 생성)

서버와 클라이언트에 같은 코어 버전을 사용합니다. 선택 애드온은 `OUTPUT/`에 포함되어 있으며 서버의 plugins 폴더에 설치합니다.

## 개발 문서
- [시작 안내](START-HERE.txt)
- [개발자 가이드](DEVELOPER-GUIDE-KO.md)
- [API 및 애드온 구조](ADDON-MODULES-KO.txt)
- [0.9.9.6.1 변경 내역](UPDATE-0.9.9.6.1-KO.txt)

## 프로젝트 구조
- `src/`: Forge 코어 소스 및 리소스
- `ADDONS/`: 선택 애드온 및 SDK
- `EXAMPLE-API/`: API 예제
- 공유 ZIP 가져오기/내보내기 지원 (예제 파일은 코어에 미포함)
- `TOOLS/`: 아이콘 생성 스크립트
- `OUTPUT/`: 포함된 선택 애드온 및 빌드 출력

비공개 개발 저장소. 원본의 Forge 라이선스 및 크레딧은 `LICENSE.txt`, `CREDITS.txt`에 유지합니다.
