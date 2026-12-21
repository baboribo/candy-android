# Candy for Android

[![Android CI](https://github.com/baboribo/candy-android/actions/workflows/android-ci.yml/badge.svg)](https://github.com/baboribo/candy-android/actions/workflows/android-ci.yml)

Kotlin과 Jetpack Compose로 만든 비공식 YouTube Music 클라이언트입니다. 휴대폰과 폴더블 화면에서 검색, 보관함, 재생 대기열과 싱크 가사를 다룹니다. 기본 언어는 한국어입니다. Google 또는 YouTube의 공식 제품이 아닙니다.

## 처음 실행하기

JDK 21, Android SDK 37과 Build Tools 36.0.0을 준비하고 Android Studio에서 저장소 루트를 엽니다. Android 12(API 31) 이상 기기 또는 에뮬레이터를 연결합니다.

계정 없이 화면과 탐색을 확인하려면 아래 명령으로 샘플 모드를 설치하세요. 샘플 모드에는 실제 스트리밍과 서버 가사가 없습니다.

```sh
./gradlew :app:installDebug -PcandyMock=true
```

기본 빌드는 `./gradlew :app:assembleDebug`입니다. 출력은 `app/build/outputs/apk/debug/app-debug.apk`입니다. 실서비스 연동은 외부 서비스의 변경에 따라 중단될 수 있습니다. 계정과 콘텐츠에 적용되는 약관 및 권한을 확인하세요. [YouTube 이용약관](https://www.youtube.com/t/terms)

## 이전 테스트 앱에서 이동하기

새 디버그 앱 ID는 `dev.ema.candy.debug`입니다. 이전 앱과 나란히 설치할 수 있습니다. 새 앱에서 다시 로그인하고 보관함과 설정을 확인한 뒤 기존 앱 삭제 여부를 결정하세요. 이전 앱을 지우면 기기에만 남아 있던 대기열과 설정을 잃을 수 있습니다. 로그인 쿠키와 캐시는 복사하지 않습니다.

로컬 디버그 빌드는 개발 PC의 디버그 키를 사용합니다. CI는 실행마다 임시 키를 사용하므로 서로 다른 실행에서 받은 APK는 덮어 설치되지 않을 수 있습니다. 지속적인 테스트는 동일 PC에서 빌드하세요. 정식 배포용 서명 키는 포함하지 않습니다.

## 가사와 개인정보

기본 빌드에는 Candy 운영 서버 주소와 키가 없습니다. 별도 호환 서버를 운영하는 경우에만 추적되지 않는 루트 local.properties 파일에 `lyrics.server.url`(HTTPS)과 `lyrics.server.key`(공개용 publishable 키)를 함께 설정하세요. 이 값은 APK에서 읽을 수 있습니다. 서버 관리 키와 AI 제공자 키를 넣지 마세요. [가사 형식](docs/lyrics-format.md)

실계정 모드는 기기의 WebView 세션을 사용합니다. 오류를 보고할 때 쿠키, 요청 헤더, 개인 재생 기록, 서명된 미디어 주소를 제거하세요. 보안 문제는 [비공개 보고 안내](SECURITY.md)를 따르세요.

## 개발과 테스트

```sh
python3 scripts/check-public.py
python3 scripts/check-candy-ui.py
./gradlew :app:testDebugUnitTest :ui-catalog:testDebugUnitTest
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :ui-catalog:assembleDebug
```

- `app`은 계정, 탐색, 재생, 가사와 설정을 담당합니다.
- `designsystem`에는 공통 컴포넌트와 글꼴, 테마가 있습니다.
- `ui-catalog`에서 컴포넌트 상태를 확인할 수 있습니다.
- 화면 테스트 결과는 각 모듈의 `build/screenshots/`에 저장합니다. 합성 음원으로 재생 경계를 검사하는 기기 테스트는 별도 Player instrumentation 워크플로에서 실행합니다.

## 라이선스

Candy 자체 코드에는 [GNU GPL 버전 3만](LICENSE) 적용됩니다. 외부 구성 요소와 폰트의 조건은 [NOTICE.md](NOTICE.md)에서 확인하세요. 음악, 가사, 앨범 이미지에 대한 권리는 해당 권리자에게 있습니다.
