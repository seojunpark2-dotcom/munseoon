[**문서온 v1.1.0 APK 바로 다운로드**](https://github.com/seojunpark2-dotcom/munseoon/releases/download/v1.1.0/Munseoon-1.1.0.apk)

# 문서온

내려받은 PDF, 엑셀, 파워포인트를 휴대폰에서 광고 없이 열고 사본을 저장하는 Android 앱입니다. 로그인과 인터넷 권한이 없습니다. 기기에 저장된 문서로 오프라인에서 사용할 수 있습니다.

<img src="docs/home.png" width="30%" alt="문서온 첫 화면"> <img src="docs/sheet.png" width="30%" alt="엑셀 시트 스크롤"> <img src="docs/slides.png" width="30%" alt="한글 슬라이드 미리보기">

## 설치와 사용

Android 8.0 이상, ARM64(arm64-v8a) 기기용입니다. [릴리스](https://github.com/seojunpark2-dotcom/munseoon/releases/tag/v1.1.0)에서 다운로드 파일명에 맞는 [SHA-256 확인 파일](https://github.com/seojunpark2-dotcom/munseoon/releases/download/v1.1.0/Munseoon-1.1.0.apk.sha256)도 받을 수 있습니다.

1. 맨 위 링크로 APK를 받습니다. Android가 요청하면 다운로드에 사용한 앱의 ‘알 수 없는 앱 설치’를 허용하고 APK를 열어 설치합니다.
2. 문서온에서 **파일 선택하기**를 누르거나 파일 관리자에서 문서를 눌러 **연결 프로그램 → 문서온**을 선택합니다. 앱에 따라 **공유**에서도 열 수 있습니다.
3. PDF와 파워포인트는 위아래로 스크롤합니다. 두 손가락이나 두 번 누르기로 확대하고, 하단의 페이지 번호를 누르면 원하는 쪽으로 이동합니다. 여러 쪽이 보이면 한 쪽을 눌러 작업 대상을 정할 수 있습니다.
4. 엑셀은 시트 화면에서 가로와 세로로 이동합니다. 아래 탭을 눌러 시트를 바꿉니다. **도구 → 인쇄 미리보기 및 PDF 도구**에서 인쇄용 페이지를 확인하고 **시트로 돌아가기**를 누르면 다시 표를 볼 수 있습니다.
5. **도구**에서 작업을 선택하고 저장할 이름과 위치를 고릅니다. 수정은 한 번에 한 항목씩 처리합니다. 이어서 편집하려면 저장한 사본을 다시 열어 주세요.

홈의 **최근 문서**에는 성공적으로 연 문서의 이름, 형식과 위치를 기기 안에 최대 10개까지 기록합니다. 최근 3개가 먼저 보이고 **모두 보기**를 누르면 나머지도 볼 수 있습니다. ×는 목록에서만 지웁니다. 파일을 옮겼거나 공유 앱이 임시 권한만 제공한 경우 파일을 다시 선택하세요.

| 형식 | 지원하는 작업 |
| --- | --- |
| PDF | 메모 위치 지정, 한 페이지 90° 회전, 뒤에 PDF 추가, 원하는 페이지 추출·재배열, 두 단계 이미지 압축, 현재 페이지 PNG 저장 |
| XLSX | 시트 보기, 기존 일반 셀 값 수정, 인쇄 미리보기, PDF·PNG 저장 |
| XLS | 시트 보기, 인쇄 미리보기, PDF·PNG 저장 |
| PPTX | 인쇄 미리보기, 기존 텍스트 조각 수정, PDF·PNG 저장 |
| PPT | 슬라이드 연속 보기, PDF·PNG 저장 |

오피스 문서에서 PDF 도구를 사용하면 결과는 PDF로 저장됩니다. 예를 들어 병합할 앞 문서를 연 뒤 **도구 → PDF 병합**으로 다음 PDF를 선택합니다. **페이지 분리**에서 `3, 1-2`를 입력하면 원본 3, 1, 2쪽이 순서대로 한 파일에 저장됩니다.

## 알아 두세요

- 기기에 없는 글꼴, 인쇄 영역과 용지 설정, 복잡한 표·수식·도형의 배치는 PC와 다를 수 있습니다. 애니메이션은 재생하지 않습니다. 원본을 보관하고 중요한 문서는 결과를 확인하세요.
- 편집 목록의 번호는 문서 내부 시트·슬라이드 파일 번호라서 재정렬한 문서에서는 표시 순서와 다를 수 있습니다. 엑셀 수식, 보호된 시트와 빈 셀은 편집 대상에서 제외합니다. 수식의 캐시 값은 다른 앱에서 재계산할 때까지 이전 값일 수 있습니다.
- 숫자 셀을 수정할 때는 일반 정수나 소수로 입력하세요. 지수 표기(예: 1E3)나 맨 앞에 0이 붙은 값은 텍스트로 저장됩니다.
- PDF 메모는 페이지에 그려집니다. 기존 본문을 직접 수정하지 않습니다. 압축은 화면을 JPEG로 바꾸므로 검색·링크·양식 기능을 잃습니다. 결과가 더 클 때는 저장을 제안하지 않습니다. 편집으로 전자서명이나 일부 주석이 유지되지 않을 수 있습니다.
- 입력 파일당 최대 200MiB입니다. 일반 셀·문구 편집은 XML 구성 파일당 6MB, 편집 항목 25,000개까지 지원합니다. 암호화된 파일, 매우 큰 문서 또는 손상된 파일은 열리지 않거나 편집이 제한될 수 있습니다. 작업 중에는 앱 전용 캐시를 사용합니다. 클라우드 위치를 직접 선택하면 해당 파일 제공자가 동기화할 수 있습니다.

## 빌드

JDK 17 또는 21, Android SDK 35, Python 3이 필요합니다. ANDROID_HOME을 설정한 뒤 실행합니다.

```sh
python prepare_engine.py
./gradlew assembleDebug
./gradlew connectedDebugAndroidTest lintDebug
```

Windows에서는 gradlew.bat를 사용합니다. 엔진은 [F-Droid LibreOffice Viewer](https://f-droid.org/en/packages/org.documentfoundation.libreoffice/) 26.2.7.3의 ARM64 빌드(135)에서 가져오며 SHA-256을 검증합니다. 같은 APK를 이미 가지고 있다면 `python prepare_engine.py 경로`로 지정합니다. 배포용 빌드는 assembleRelease 후 별도 키로 서명합니다. 서명 자료는 저장소에 포함하지 않습니다.

## 오픈소스

- [LibreOffice 소스 26.2.7.3](https://github.com/LibreOffice/core/tree/libreoffice-26.2.7.3)와 [빌드 정보](https://gitlab.com/fdroid/fdroiddata/-/blob/master/metadata/org.documentfoundation.libreoffice.yml). 런타임과 Android Bootstrap Java 파일은 MPL 2.0 및 해당 구성요소별 라이선스를 따릅니다. 문서온은 초기화에 Context를 사용하고 로그 리다이렉션을 해제했으며 폰트 캐시 경로를 변경했습니다. 수정한 소스는 이 저장소에 있습니다.
- [PDFBox Android](https://github.com/TomRoush/PdfBox-Android) 2.0.27.0과 [Apache PDFBox](https://pdfbox.apache.org/)는 Apache 2.0입니다. [라이선스 고지](app/src/main/assets/notices)를 참조하세요.

문서온은 독립적으로 제작한 앱입니다.
