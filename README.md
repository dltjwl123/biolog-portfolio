<img align="right" width="88" src="biologWeb/public/assets/chorokdam-symbol.png" alt="초록담 심볼">

# 초록담 · Biolog

산책 중 발견한 식물을 사진으로 식별하고, 관찰한 장소와 함께 나만의 도감에 기록하는 모바일 앱입니다. 사진만으로 판단하기 어려울 때는 다른 사용자와 종에 대한 의견을 나눌 수 있습니다.

**[사진 업로드](biologApp/src/api/imageUploads.ts) · [관찰 저장](biologServer/src/main/java/com/biolog/biologserver/observation/service/ObservationService.java) · [지도 조회](biologServer/src/main/java/com/biolog/biologserver/observation/repository/ObservationRepository.java) · [테스트 실행](#테스트-실행)**

## 구현에서 살펴볼 점

### 같은 사진을 두 번 처리하지 않으려면

모바일 네트워크가 끊겨도 서버에서는 동정이나 저장이 끝났을 수 있습니다. 두 단계의 재시도를 각각 처리합니다.

- **동정 요청**에서 서버가 업로드 세션을 먼저 선점합니다. 같은 요청이 완료된 뒤 다시 들어오면 저장해 둔 응답을 반환합니다. 다른 요청이 같은 세션을 사용하거나 처리 중인 경우에는 충돌로 응답합니다. [세션 처리](biologServer/src/main/java/com/biolog/biologserver/storage/service/DirectImageUploadService.java) · [재시도와 동시 요청 테스트](biologServer/src/test/java/com/biolog/biologserver/storage/service/DirectImageUploadTests.java)
- **관찰 저장**에서 앱은 동정 ID를 `Idempotency-Key`로 보냅니다. 서버는 사용자와 키로 기존 기록을 조회합니다. 새 기록과 도전 과제 진행 내역은 같은 트랜잭션에서 저장하며, 재시도 응답에서는 이미 지급한 보상을 다시 알리지 않습니다. [앱 요청](biologApp/src/api/observations.ts) · [저장 테스트](biologServer/src/test/java/com/biolog/biologserver/observation/service/ObservationServiceTests.java)

### 공개 지도에서 관찰 위치를 보호하려면

관찰자는 공개, 위치 흐리기, 비공개 중 하나를 선택합니다. 위치를 흐린 기록은 원래 좌표와 공개용 좌표를 따로 저장합니다. 다른 사용자의 지도 검색과 마커 묶음 계산에도 공개용 좌표를 적용해 상세 화면과 지도 결과가 일치하도록 했습니다.

[좌표 생성](biologServer/src/main/java/com/biolog/biologserver/observation/domain/ObscuredLocationGenerator.java) · [상세 응답](biologServer/src/main/java/com/biolog/biologserver/observation/dto/ObservationDetailResponse.java) · [사용자별 지도 조회 테스트](biologServer/src/test/java/com/biolog/biologserver/observation/repository/ObservationCollectionRepositoryIntegrationTests.java)

### 여러 요청의 인증이 동시에 만료되면

앱은 진행 중인 갱신 요청을 공유합니다. 이전 세션의 응답이 늦게 도착해도 새 로그인을 지우지 않는지 검사합니다. 웹 관리자 화면도 동시 갱신을 하나로 모으고, 접근 권한이 없는 요청과 인증 만료를 구분합니다.

[앱 세션 관리](biologApp/src/features/auth/contexts/AuthContext.tsx) · [앱 경합 테스트](biologApp/test/auth-session.test.mjs) · [웹 API](biologWeb/src/api.ts) · [웹 테스트](biologWeb/test/react-site.test.mjs)

## 사진에서 관찰 기록까지

```mermaid
sequenceDiagram
    actor User as 관찰자
    participant App as 모바일 앱
    participant API as Spring Boot
    participant DB as 데이터베이스
    participant S3 as 이미지 저장소
    participant Plant as Pl@ntNet
    User->>App: 촬영 또는 앨범 사진 선택
    App->>App: 사진을 한 장씩 축소하고 JPEG로 변환
    App->>API: POST /api/image-upload-sessions
    API->>DB: 업로드 세션과 파일 정보 저장
    API-->>App: 세션 ID와 파일별 서명 URL
    App->>S3: PUT으로 사진 직접 업로드
    App->>API: POST /api/identifications
    API->>DB: 사용자와 용도를 확인하고 세션 선점
    API->>S3: 서버 전용 사본 생성 후 크기와 헤더 검증
    API->>Plant: 이미지 스트림과 촬영 부위 전송
    Plant-->>API: 후보 종과 신뢰도
    API->>DB: 세션 처리 결과 기록
    API-->>App: 후보 목록과 저장용 토큰
    User->>App: 후보 종, 위치, 공개 범위 선택
    App->>API: POST /api/observations
    API->>DB: 같은 사용자의 중복 저장 확인
    alt 처음 저장하는 관찰
        API->>S3: 관찰 기록용 경로로 사진 복사
        API->>DB: 관찰 기록과 도전 과제 진행 내역 저장
        API-->>App: 저장한 관찰과 새 도전 과제 결과
    else 이미 저장된 관찰
        API-->>App: 기존 관찰 반환
    end
    App-->>User: 저장 결과 표시
```

[사진 API 진입점](biologServer/src/main/java/com/biolog/biologserver/storage/controller/DirectImageController.java)에서 동정 요청을 받습니다. [동정 서비스](biologServer/src/main/java/com/biolog/biologserver/identification/service/IdentificationService.java)는 외부 결과를 후보 목록으로 바꾸고, [한국어 이름 조회](biologServer/src/main/java/com/biolog/biologserver/identification/localization/KoreanSpeciesNameService.java)는 iNaturalist 조회 결과를 비동기로 캐시합니다.

## 저장소 구성

| 디렉터리 | 주요 기능 | 기술 |
| --- | --- | --- |
| [biologApp](biologApp) | 촬영, 종 비교, 지도, 도감, 커뮤니티 의견 | React Native 0.86, Expo SDK 57, TypeScript |
| [biologServer](biologServer) | 동정, 관찰 저장과 조회, 인증, 도전 과제, 신고 처리 | Java 25, Spring Boot 4.1, JPA, Flyway, PostgreSQL |
| [biologWeb](biologWeb) | 계정 삭제 요청, 관리자 인증과 신고 검토 | React 19, TypeScript, Vite |

## 테스트 실행

Node.js 24와 JDK 25에서 검증했습니다. 각 명령은 저장소 루트에서 시작합니다. 처음 실행할 때는 의존성을 내려받을 인터넷 연결이 필요합니다. 테스트에는 운영 계정이나 외부 서비스 키가 필요하지 않습니다.

### 서버

```sh
cd biologServer
./gradlew test testImageStreaming
```

Windows PowerShell에서는 `.\gradlew.bat test testImageStreaming`을 실행합니다. 기본 테스트는 H2 인메모리 DB와 실행할 때 생성한 인증 키를 사용합니다. [스트리밍 테스트](biologServer/src/test/java/com/biolog/biologserver/storage/service/StoredImageStreamingTests.java)는 모의 저장소에서 64 MiB 스트림 8개를 동시에 읽습니다. `testImageStreaming`은 JVM 최대 힙을 128 MiB로 제한해 이 테스트를 한 번 더 실행합니다.

### 모바일 앱

```sh
cd biologApp
npm ci
npm test
npm exec --offline -- tsc --noEmit
npm exec --offline -- eslint . --max-warnings=0
```

### 웹

```sh
cd biologWeb
npm ci
npm test
npm run lint
npm run build
```

`npm run dev`로 [계정 삭제 안내](http://127.0.0.1:4173/account-deletion/)와 [관리자 로그인 화면](http://127.0.0.1:4173/admin/)을 확인할 수 있습니다. 웹의 기본 API 주소는 로컬 서버입니다. 인증 메일 발송과 로그인에는 별도 설정이 필요합니다.

## 공개본의 범위

이 저장소는 코드 검토와 테스트를 위한 독립 스냅샷입니다. 배포 자동화, 실제 클라우드 리소스 설정, 서명 파일, 운영 계정과 원본 변경 이력은 포함하지 않았습니다. 웹의 개인정보처리방침과 약관 데이터는 검증용 예시입니다.

앱의 원격 업데이트를 껐으며, 소셜 로그인과 지도, 푸시, 이미지 저장, 식물 동정에는 별도 개발 환경이 필요합니다. [앱 환경 변수 예시](biologApp/.env.example)는 공개 설정만 담습니다. 서버를 직접 기동할 때는 별도 환경에서 `JWT_SECRET`을 설정해야 합니다. 실제 사용자 정보는 테스트에 사용하지 마세요.
