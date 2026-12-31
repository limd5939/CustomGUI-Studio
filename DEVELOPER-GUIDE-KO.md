# Custom GUI Studio Core — 개발자 유지보수 가이드

대상: 0.9.7.7 (0.9.7.6 기반 가독성 개선판)
Minecraft 1.20.1 / Forge 47.4.13 / Mohist 1.20.1 / JDK 17.
코어 단독 설치 가능. 상점 0.3.0, 퀘스트 0.5.0은 선택 설치이며 이번에는 기능 변경 없음.

## 1. 처음 읽을 파일

아래 경로는 src/main/java/dev/customgui/ 기준이다.

| 담당 영역 | 파일 | 진입점 / 역할 |
|---|---|---|
| 모드 초기화 | CustomGui.java | Sync.init() |
| 편집기 및 런타임 | Studio.java | Studio.Editor, ScaledScreen, Element, Layout, Trade, Manager |
| 저장과 미디어 참조 | Studio.java | load, save, refs, texture, importZip, exportZip |
| 네트워크 | Sync.java | handle, server, openRuntime, pack, unpack, inventory |
| 클라이언트 요청 | ClientSync.java | open, edit, request, receive |
| 임시 로딩 / 사전 다운로드 | MediaLoading.java, PreloadClient.java | 리소스 준비 및 다운로드 |
| 외부 GUI 열기 | GuiOpenApi.java | open(ServerPlayer, String), /cguiopen |
| 모듈 탐색 | AddonCenter.java, AddonClient.java, AddonModules.java, AddonTools.java | 제공자 / 활성화 기능 |
| 공개 데이터 API | api/DynamicListApi.java | register, resolve, activate, Registration.close |
| Bukkit 서비스 연동 | BukkitBridge.java | 외부 제공자 탐색 및 호출 |
| 동적 목록 | DynamicServer.java, DynamicClient.java, DynamicLayout.java, DynamicSessions.java, DynamicRouter.java | 세션, 행 생성, 응답, 동작 검증 |
| 데이터 바인딩 | BindingData.java, BindingWorkspace.java, ApiAuthoring.java | 필드 선택 / 템플릿 |
| 디자인 | DesignData.java, DesignWorkspace.java, DesignRenderer.java, SurfaceRenderer.java, SurfaceStyle.java, TooltipRenderer.java | 요소 상태와 툴팁 |
| 드래그/도킹 UI | FloatingWorkspace.java, DockGeometry.java, EditorTheme.java | 편집기 패널 |
| 스크롤 | ScrollScene.java, ScrollSkin.java, ScrollAuthoring.java | 영역, 스크롤 스킨, 편집 |
| 미디어 | MediaCache.java, GifData.java, GifTexture.java, VideoTexture.java, VideoDecoder.java, VideoAudio.java, Playback.java | 디코딩, 캐시 및 렌더 |
| 폰트 / 아이템 | FontLibrary.java, ItemPicker.java, ItemPickerModel.java | 라이브러리, 검색 및 선택 |
| 선택 애드온 편집 | QuestEditor.java, QuestCatalog.java, QuestSlots.java, ShopEditor.java, ShopCatalog.java | 기능 등록 시에만 사용 |

Studio.java는 아직 큰 클래스이다. 이번 버전은 클래스/메서드/필드 이름을 변경하지 않으며 기존 JSON 저장 형태와 API의 호환성을 우선한다.

## 2. GUI 열기 흐름 (현재 실제 구현)

서버의 GuiOpenApi.open 또는 관리자 /cguiopen
→ Sync의 kind 27 요청
→ ClientSync.open / request (kind 2, 응답 kind 3)
→ Sync.openRuntime에서 서버 저장 레이아웃 및 리소스 준비
→ ClientSync.receive의 Transfer 조립
→ MediaLoading에서 비동기 압축 해제 및 클라이언트 텍스처 준비
→ Studio.Editor (런타임 화면)

서버의 경로, 권한, 리소스 검증은 Sync와 DynamicServer가 담당한다.
현재 임시 MediaLoading 화면은 그대로 유지되어 있으므로 투명 GUI 로딩 깜빡임 수정은 다음 버전의 작업이다.

## 3. 아르카코어 등 외부 플러그인 연동

기존 공개 진입점은 그대로 유지된다. 실제 아르카코어 API 명세/버전이 공급되지 않았으므로 전용 어댑터가 생성되거나 검증된 것은 아니다.

- Forge 모드: 서버 메인 스레드에서 dev.customgui.GuiOpenApi.open(player, layoutName)을 호출한다.
- Bukkit/Mohist 플러그인: 현재 지원 경로는 관리자 콘솔 명령 /cguiopen <player> <layout> 이다. Mohist에서 콘솔 라우팅이 지원되는 경우 Bukkit의 콘솔 디스패치를 사용한다.
- 이름은 Sync.name에서 검증하는 규칙을 따른다. GuiOpenApi.open의 true는 화면 렌더 완료가 아닌 요청 전송 성공이다.
- 동적 데이터: dev.customgui.api.DynamicListApi (Forge) 또는 ADDONS/SDK/CustomGUI-Bukkit-Bridge-API-1.2.0.jar의 DynamicListProvider (Bukkit).
- Forge 제공자 등록은 DynamicListApi.register(key, provider[, action]); 반환 Registration을 보관하고 종료 시 close한다.
- Bukkit 제공자는 서비스 타입 DynamicListProvider를 ServicesManager로 등록하고 종료 시 unregisterAll(this). SDK 자체를 plugins/mods에 넣지 않는다.
- API가 없는 경우에도 코어 편집기는 동작해야 한다. 추가 기능은 연결 여부로 판단한다.
- 외부 입력은 현재 서버의 플레이어 UUID, 저장 레이아웃 및 실제 데이터로 검증한다. 클라이언트가 보내는 행 정보, 수량, 권한을 그대로 신뢰하지 않는다.
- 자세한 기존 명세: DYNAMIC-LIST-API-KO.txt, API-ADDON-CENTER-KO.txt, BUKKIT-BRIDGE-KO.txt, ADDON-MODULES-KO.txt의 버전별 변경 사항. 예제: EXAMPLE-API/DemoAddon.java, ADDONS/bridge-api, ADDONS/shop, ADDONS/quest.

## 4. 코드 수정 원칙

- UTF-8, 공백 4칸, 메서드 사이 빈 줄. 긴 호출은 인자 단위로 줄바꿈한다.
- 지속 저장 필드명, API 메서드, 네트워크 프로토콜 번호를 임의로 변경하지 않는다.
- 화면 및 GPU/텍스처 조작은 클라이언트 스레드에서 수행한다. 서버 권한/데이터 변경은 서버 메인 스레드에서 수행한다.
- UI 편집 전후 반응, 실제 서버 화면, ZIP 저장/불러오기를 모두 확인한다.
- 포맷 변경과 기능 변경을 분리해 리뷰한다. 이번 판에서 주요 클래스 분해는 하지 않았다.

## 5. 이후 기능 개발 묶음

- 첫 기능 묶음: GUI 로딩 개선, 읽기 전용 개인 인벤토리 표시, 플레이어 3D 모델.
- 다음 묶음: 드래그/확대 컨테이너, 런타임 GUI 창 이동, 입력 검증/초기화.
- 이후: 공용 디자인·툴팁/애니메이션, 조건부 표시·외부 API 정리 등 2~3개씩 개발하고 하나의 ZIP으로 배포한다.
- 실제 아이템 이동은 별도의 서버 권한 및 인벤토리 검증 설계 이후 진행한다.

## 0.9.8.0 신규 코어 모듈

- `PlayerInventoryLayout.java`: 바닐라 인벤토리 번호 및 그리드 계산 (클라이언트 클래스에 의존하지 않음).
- `PlayerElements.java`: 로컬 플레이어 인벤토리/모델 렌더링, 읽기 전용.
- `GuiPreparation.java`: 공통 비동기 디스크 준비 및 클라이언트 리소스 진행.
- `ClientSync.java`: 런타임 GUI는 임시 Screen 없이 준비 후 전환. 연결 및 화면 변경 시 취소.
- Forge 네트워크 핸드셰이크 92: 클라이언트와 서버 코어 동일 버전 필요. 애드온 API는 변경하지 않음.

## 0.9.8.1

- `RuntimeCanvas.java`: 사용자 시점 전용 변형, 배율 제한 및 마우스 기준 줌.
- `RuntimeCanvasPanel.java`: GUI별 카메라 설정. 레이아웃 원본 위치는 변하지 않음.
- `UiPrefs.selectGroupOnCanvas`: 편집기 사용자 환경설정, 캔버스 클릭 시 그룹 단위 선택.
- `Element.scrollBackgroundHover`: 스크롤 영역 배경 호버/누름 상태 기본 OFF. 내부 카드 독립.
- 프로토콜 93, 서버/클라이언트 동일 코어 요구.

## 0.9.8.2
- `StudioConfirm`: ScaledScreen 기반 공통 모달. 결과 콜백은 한 번만 실행하며 ESC는 취소.
- `PlayerElements` / `PlayerInventoryLayout`: 핫바 클릭 hit-test 및 선택 표시, 간결한 툴팁, 모델 위치/추적 감도.
- 새 동작 값은 Element에 저장되며 기본값은 이전 동작을 유지한다.
- 핫바 변경은 로컬 플레이어의 기존 선택 인덱스만 사용하며, 별도 아이템 이동 패킷을 추가하지 않는다.

### 0.9.8.3 요소 연출
- `ElementMotion`: 저장 설정, 조건 판정, 시간 기반 전환, 역변환 수학. Minecraft 의존 없음.
- `MotionPanel`: 편집 UI와 입력 검증, 적용/실행 취소 체크포인트.
- `MotionRuntime`: 화면/페이지별 일시 상태와 실제 그려진 좌표의 클릭 역변환. 텍스처 생성 없음.
- 기존 JSON에는 선택적 `motion` 필드만 추가. null 또는 기본값은 기능 비활성.
- 서버 검증 및 API는 별개로 유지. 조건은 사용자 화면의 표현에만 사용.
- `TESTS/ElementMotionTest.java`로 순수 Java 전환/좌표/조건 회귀 테스트 가능.

### 0.9.8.4 이벤트 알림 및 연출
- `NoticeStyle`은 GUI별 알림 문구, 표시 위치 및 스타일의 순수 Java 모델.
- `NoticePanel` / `NoticeRenderer`는 편집과 표시 담당. 결과의 승인 여부를 수정하지 않음.
- `DynamicServer`가 승인 여부와 종류 및 서버 검증 후 이름/수량을 전달. 코어의 일반 거래 응답은 요청 종류/승인 여부를 별도 필드로 전달.
- `ElementMotion`은 legacy 거리/확대 기본값 유지, 시작 배율/직접 X/Y 및 알파 보간 추가.
- `MotionPaint`는 텍스처 상태를 finally에서 복원하고, 표면/텍스트는 명시적으로 알파 조합.
- 프리셋은 Layout.motionPreset, 알림은 Layout.notice, 적용은 Undo 체크포인트.

### 0.9.8.5: Scene & Group Motion
- `SceneMotion`: GUI 전체 전환 설정/상태 기계, 순수 Java. 페이지 전환은 OUT → 실제 페이지 교체 → IN.
- `GroupMotionRuntime`: 일반 그룹의 중심을 기준으로 이동·배율을 계산하고 `MotionRuntime`에서 기존 요소 프레임과 합성.
- `SceneMotionPanel`, `MotionSample`: 설정 초안과 샘플 재생. 적용 전 영구 모델을 바꾸지 않음.
- `Layout.sceneMotion`, `Folder.motion`, `ElementMotion.Settings.easing`: 기존 JSON 호환(미설정 시 연출 없음/기존 smooth).
- 미리보기/실사용 전환 중 입력 보호; GUI 세계 배경과 이벤트 알림은 고정. 스크롤 그룹은 전체 GUI 연출만 지원.

### 0.9.8.6: Timeline & Event Motion
- `TimelineMotion`: 5-track settings, sanitized values, deterministic math and playback state. `Element.timeline` 없으면 기존 동작 유지.
- `TimelineRuntime`: 렌더 시 활성 요소 캐시. 페이지 진입, 클릭, 기존 서버 알림 분류에서만 재생 신호를 받음. 서버 명령/거래 재발행 없음.
- `MotionRuntime`: 기존 기본 애니메이션, 개별 타임라인, 그룹 변환 합성. 회전 포함 좌표 역변환으로 클릭 위치 계산.
- `TimelinePanel`, `TimelineSample`: 트랙 시작/길이 편집, 시각적 바 드래그, 샘플 재생·탐색.
- `TimelinePresets`: 로컬 3개 슬롯. 저장 시 GUI 종속 버튼 ID 제외. 복사/복제 시 함께 복사한 버튼의 ID 재연결.

### 0.9.8.7
- `TimelineMotion.Track.keys`: 시작/끝을 제외한 오프셋 ms 및 값, 최대 12개, 정렬/중복 처리.
- `TimelineRuntime`: 조건 판정(프레임 공통 컨텍스트), 조건 상승 에지 트리거, 불충족 상태 처리.
- `KeyframePanel`, `TimelineConditionPanel`: 초안 편집, 적용 전 원본 변경 없음.
- `ComponentLibrary`, `ComponentLibraryPanel`: 클라이언트 로컬 디자인 슬롯, 원자적 JSON 저장, ID 재생성. 게임 명령 및 연동 정보는 복제하지 않음. 에셋은 기존 로컬 참조를 유지.

### 0.9.8.8
- `ChoiceMenu`: ScaledScreen 공통 펼침 메뉴, 선택/키보드/스크롤 모달 입력.
- `ResponsiveLayout`: 순수 배율 계산, 앵커 변위, 링크 순환/누락 처리와 ID 재매핑.
- `ResponsiveRuntime`: 페이지 ScrollScene 블록과 유효 뷰포트 크기를 기준으로 배치 캐시.
- `ResponsivePanel`: GUI 배율 및 개별/일괄 앵커 편집. 런타임 좌표만 변환하고 저장 원본은 유지.
- `ScrollScene.Region`: 앵커 마커 이동, 콘텐츠/클립/스크롤바/포인터 좌표 일치.

### 0.9.8.9 작업 공간 및 반응형 크기
- EditorIcons: 32px 모노크롬 아틀라스. Studio.icon에서 공통 사용.
- ResponsiveLayout.Anchor: stretchX/Y, followRight/Bottom 기본 false.
- ResponsiveRuntime: 위치/크기 캐시, ScrollScene 지역 크기와 동일한 계산.
- 일반 요소 렌더/클릭 동안만 크기를 적용하며 finally에서 원본 크기 복원.
- ResponsivePreviewPanel: 실제 런타임 위치/크기 계산을 사용하는 배치 도식.
- TESTS/ResponsiveSizingCheck.java: 크기 증가/축소, 연결 간격, 스크롤 및 원본 보존 검증.

### 0.9.9.0 공유 템플릿
- `EditorIcons`는 알파 정리된 아틀라스를 명시적 블렌딩 상태에서 렌더링한다.
- `TemplateGallery`는 Manager의 서버 이름 목록을 이용해 복사본을 생성한다. 기존 서버 권한/전송 계층을 재사용하며 직접 발행하지 않는다.
- `Studio.importSharedZip`은 스트림과 예약 이름을 입력으로 받으며 기존 이미지 검사/이름 매핑을 적용한다. 명령과 이벤트 단계는 가져올 때 정리된다.
- `SharedLayoutNames`: 이름 충돌 회피 로직, 독립 테스트.
- 0.9.9.1부터 예제 ZIP과 예제 생성기를 코어 배포 및 리소스에서 제외한다. `TOOLS/generate_editor_icons.py`는 아틀라스를 재생성한다. 빌드 과정에 Python은 필요 없다.


### 0.9.9.1 동적 상품 경제
- `ShopCatalog.Product`: 기존 price/side 기록은 에메랄드로 읽는다. currency=default|vault|internal이면 buyPrice/sellPrice와 maxUnits, personalLimit/globalLimit을 사용한다. 구매/판매 각각 또는 both.
- `CatalogShop`: 애드온 등록/권한 확인 이후 코어에서 화폐 상품 스냅샷과 거래를 검증한다. 기존 에메랄드 상품만 bridge configuredRows/configuredClick으로 전달한다. 플러그인 0.3.0 그대로 사용.
- `Bank` / `executeTrade` / `Stock`를 상품 슬롯과 공용화한다. 재고는 layout 이름 + 상품 ID 기반 UUID로 구분한다.
- 동적 거래 패킷: 기존 token/container/rowId에 buy|sell, 묶음 수, 실제 backend(vault|internal)를 추가. 금액/상품/한도는 서버 정의만 사용한다. 자동 경제 전환 시 다른 화폐로 결제하지 않는다.
- UI는 기존 Trade 공통 창을 재사용. 목록에 잔액, 구매가/판매가, 남은 재고 바인딩 추가. 템플릿 편집 미리보기에서는 실제 거래 없음.
- 명시적 Vault는 Vault 및 등록된 경제 제공자가 필요하고, 실패 시 자체 화폐로 대체하지 않는다. EssentialsX Economy는 Vault 제공자로 연결. GUI 공통 방식 auto는 기존의 자체 화폐 fallback을 유지한다.
- 네트워크 프로토콜 97: 서버 및 클라이언트 코어 동시 교체.

### 0.9.9.2 상품 표시 및 공유 ZIP 검토
- ShopCatalog.Product의 currencyName / detailFormat은 표시용 필드. 기본 공백으로 이전 데이터 유지.
- ShopCatalog.row + BindingData.bind: 상품 가격/재고/잔액 바인딩을 한 번 확장하고 길이를 제한한다. 실제 결제 currency/price/stockId 경로와 분리.
- ShopTextEditor: ShopEditor draft에만 적용하며 상품 적용 이후 GUI 저장 시 확정.
- SharedZipArchive: 순수 JDK ZIP 읽기, 경로/중복/크기/항목 수 검사, 파일 시스템 쓰기 없음.
- SharedZipReview: Layout 구조 및 미디어 검증, API/링크/상품 경고와 가져오기 정책 검토.
- SharedZipReviewScreen: 동일 검토 데이터를 승인한 경우에만 가져온다. 취소 시 쓰기 없음. 저장 시 별도 서버 게시.

## 0.9.9.3: 조건 / 클릭 이벤트 / 진단
- `VisibilityRules`: 순수 규칙 검증 및 평가. `VisibilityRuntime`: 플레이어 상태 + 생성된 행 데이터, `conditionHidden`은 transient. 기존 `runtimeHidden`과 결합하되 이벤트 표시 상태와 분리.
- `ClickEventRules`: 이벤트 값, 지연 범위 및 대상 검증. `ClickSequences`: live GUI에 한정된 순차 실행, 기존 WatchEvents 실행기 공유, 화면 변경 시 취소. API 생성 행 및 거래 요소는 제외.
- `LayoutDiagnostics` / `DiagnosticsScreen`: 파일 메뉴, 저장/닫기/내보내기 전 읽기 전용 검사. 명시적 검토 후 저장 가능.
- 새 JSON 필드 `visibility`, `clickEvents`는 선택 사항; 기존 레이아웃은 빈 규칙/이벤트로 유지. 공유 ZIP 및 컴포넌트 가져오기에서 클릭 이벤트 삭제.

### 0.9.9.4 GUI 변수 / 입력
- `GuiVariables`: 입력 검증, 기본값, 단일 GUI 인스턴스 Bank, 단일 치환, 분기 구문.
- `FormInput`, `FormInputPanel`, `FormInputRuntime`, `VariablePanel`: 입력 설정 및 클라이언트 UI.
- `ClickSequences`: bounded forward-only branch; no loops or variable interpolation in commands.
- `VisibilityRules`: var rules read the live Bank; never authorize server actions.
- persisted: Layout.variableDefaults, Element.inputControl. Runtime Bank is editor-local.

### 0.9.9.5
- GuiManagerModel, GuiManagerScreen: name-only server library; local category/favorite metadata.
- ClientScope: hashed local server/world/account scope; atomic replace of bounded properties files.
- PersonalVariables: opt-in client-local values; Layout.variablePersistent and variableStorageId are authored settings, not player values.
- InlineInput: existing element painter and focus routing; no separate network input packet.
- BranchPanel: structured editor for existing ClickSequences branch syntax.

### 0.9.9.6
- ManagerThumbs: 미리보기 명시적 캡처, 로컬 스코프, 페이지 단위 텍스처 생명주기.
- GuiManagerScreen: 다중 선택/분류 및 복제 요청. Sync 패킷 32/33, 서버 OP 권한과 중복 이름 검증.
- DesignClipboard: 명시적 시각 필드 복사, 대상의 기능/ID/좌표 보존.
- LayoutDiagnostics: 앵커 및 분기 등 연결 검사, DiagnosticsScreen에서 경고 요소 이동.

### 0.9.9.6.1
- 설정 저장부에서 java.util.Properties를 완전 수식하여 Studio.Properties와의 이름 충돌 방지.
- GUI 모델/네트워크/애드온 변경 없음.

### 0.9.9.7
- GuiManagerModel / ManagerFolders: 경로 계층, 부모 필터, 경로 변경과 빈 폴더 삭제.
- LayerAction: 컨텍스트 메뉴 항목을 기존 내부 액션 번호와 분리하고 새 액션을 연결.
- StylePalette / PaletteStyles / PalettePanel: 검증된 로컬 색상 및 시각 속성 프리셋. 사용자 데이터 및 PNG 경로 비복사.

## 0.9.9.8 저장 이력
- HistoryStore: 서버 JSON 스냅샷, SHA-256 변경 검사, 20개 보존, 기존 이력 읽기.
- HistoryScreen: GUI 매니저에서 OP 전용 요청(34~37), 서버 미디어 참조 검증 후 복구.
- LayoutDiagnostics: 그룹 순환/중복 검사, 반복 카드 조회 재사용.

## 0.9.9.9 즉시 거래 및 미디어 진단
- QuickTrade: 클릭 방향 정책. QuickTradeClient: 런타임 요청 상관 ID와 중복 요청 방지.
- ShopCatalog.Product.directTrade: 기존 JSON은 false. DynamicServer와 Sync에서 서버 저장 설정 확인 후 기존 거래 루틴 호출.
- ResourceAudit / ResourceAuditScreen: 로컬 미디어 참조 현황 (읽기 전용).

## 0.9.10.0 즉시 거래 버튼
- directTrade 필드는 이전 저장과 호환되며 quickMode(buy/sell/split)가 실제 클릭 매핑을 지정. 누락된 quickMode는 split.
- 일반 버튼의 quickTarget은 같은 GUI의 상품 슬롯 mediaId를 참조. 단일 ID 일치, 반복 템플릿 및 거래창 내부 제외, 서버 저장본에서 재확인. 모델 복사 및 그룹 복제에서는 함께 복제한 슬롯 ID로 연결 리매핑.
- Sync 패킷 38의 첫 바이트는 이제 구매 여부가 아닌 마우스 버튼(0/1). 프로토콜 100. 서버에서 QuickTrade.action 후 ServerEconomy.trade(...,1).
- Catalog direct mode는 QuickTrade.permits로 서버 재검증. 상품 재고 ID는 모드/버튼 변경과 독립.

## 0.9.10.1 Shift / API 상점 수정
- AppliedRows: DynamicLayout의 staging snapshot clear 이후에도 화면에서 적용된 행(backend 포함)을 DynamicClient/TooltipRenderer에서 조회.
- ShopCatalog.Product.shiftBundles/quickTip, Element.shiftBundles/quickTip/quickCatalogId 저장. 이전 누락값 Shift 8묶음, 문구 자동.
- packet 38 count 1/2 = 일반/Shift; packet 21 quick 요청 6줄 token/container/id/mouse/shift/backend. 서버가 저장된 클릭 매핑과 묶음 상한으로 실제 계산. 프로토콜 101.
- API 상품 연결 독립 버튼은 현행 provider 권한 및 등록 identity를 다시 확인. 스크롤 카드는 session/bucket 검증 유지. BulkExchangePlan으로 에메랄드 결제/지급의 원자적 계획 작성.
- 일반 거래창이나 기존 단일 에메랄드 교환은 이전 경로 사용.
