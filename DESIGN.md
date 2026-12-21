# MusicPrototype — Style Reference

이 파일은 앱의 디자인 규칙이다. UI를 바꾸기 전에 사람과 에이전트 모두 먼저 읽는다.
방향: 앱 전용 시스템(Spotify Encore처럼). 다크 전용, 모노(흑백) 강조, 큰 글자, 넉넉한 간격. 미디어 색은 전체 플레이어의 앰비언트 배경과 기존 미니 카드에만 적용한다.
주인공은 앨범 아트와 가사다. 크롬(바, 버튼, 카드)은 조용하게 물러난다.
Material 3 컴포넌트는 "부품"으로만 쓴다. 생김새(색, 모양, 모션)는 이 파일의 토큰으로 덮는다.

## Candy UI ownership — Phase 2-D2

공통 토큰·서체·아이콘·UI의 실제 소스는 `designsystem/src/main/java/dev/ema/musicprototype/ui/`에 있다. 아래의 `ui/theme`, `ui/icons`, `ui/components` 경로는 이 모듈 기준이다. 입력창은 일반 폼(44dp 최소 높이)과 검색(48dp)의 명시적 변형을 사용하며, 탐색 항목은 하단 64dp / 레일 72×56dp 규격을 공유한다. 화면별 업무 로직은 `:app`에 유지한다. 네이티브 카탈로그와 CI 소유권 검사는 [Candy UI 관리 지침](docs/candy-ui.md)을 따른다.

## Candy UI · 상태 및 템플릿 계약 (v2)

공통 다이얼로그·시트·알림·오류·입력·카드·도움말은 :designsystem의 재사용 컴포넌트로 작성한다. AppMessageDialog는 알림/확인/삭제/오류, AppInputDialog는 입력 및 검증, AppFullScreenDialog는 전체 화면 크롬을 담당한다. 실제 삭제·인증·재시도는 기능의 콜백이 결정한다. AppSheetStack은 단계 전환과 Back, AppSheetSelection/AppSheetForm은 선택과 입력의 공통 골격이다. 일반/오류/오프라인/인증/접근 제한/검색 결과 없음 및 인라인 로딩·재시도는 AppStatus/AppInlineStatus로 표현한다. 성공은 모노, 경고/오류는 지정된 상태 색만 사용한다. 스낵바의 일반/오류/성공/되돌리기/재시도 및 시트 위 반전 변형은 공통 호스트로 관리한다. 세부 API/QA는 docs/candy-ui.md를 따른다. 새 기능의 시안과 구현에는 기존 마스터/라이브러리의 변형을 사용한다.

## Tokens — Colors

모든 색은 ui/theme/Tokens.kt 의 AppColors 에서만 꺼낸다. 화면 코드에 Color(0x...) 를 쓰지 않는다.

| 토큰 | 값 | 쓰는 곳 | 대비(bg.base 기준) |
|---|---|---|---|
| bg.base | #0E0E10 | 앱 바탕 전체 | — |
| bg.raised | #18181B | 미니 플레이어, 카드, 눌린 행 | — |
| bg.overlay | #222226 | 시트, 메뉴, 다이얼로그 | — |
| line.subtle | #2A2A2F | 구분선 1dp, 입력칸 테두리 | — |
| line.strong | #3F3F46 | 가사 레일 세로선 (line.subtle 한 단계 위, 사용자 결정 v4) | — |
| text.primary | #F4F4F5 | 제목, 본문, 현재 가사 줄 | 17.5:1 |
| text.secondary | #A1A1AA | 아티스트, 부제, 시간 | 7.5:1 |
| text.tertiary | #8A8A93 | 출처 표기, 각주, 비활성 라벨 | 5.6:1 |
| accent | #F4F4F5 | 모노 강조: 재생 버튼 채움, 진행 막대, 선택된 칩 | 17.5:1 |
| accent.muted | #3F3F46 | 일반 불투명 표면의 낮은 강조 | — |
| ambient.track / ambient.muted | accent @ 50% | 전체 플레이어 남은 진행 막대·비선택 아이콘 | 동적 배경 위 3:1 목표 |
| ambient.textSecondary / ambient.lyricInactive | text.primary @ 70% / 68% | 플레이어 부제·시간·비활성 가사 | 동적 배경 위 4.5:1 목표 |
| ambient.selection | accent @ 16% (disabled 8%) | 노래/동영상 전환의 선택 표면 | — |
| status.error | #F87171 | 오류 문구·아이콘 | 7.0:1 |
| status.warning | #FBBF24 | 오프라인 배너 아이콘 | 11.6:1 |
| scrim | #000000 @ 60% | 시트 뒤 배경 | — |

규칙
- 강조는 모노다. 색 있는 강조색(노랑, 초록, 파랑 등)을 쓰지 않는다. 강조는 밝기(흰색과 회색)와 굵기로만 만든다.
- accent(흰색)는 정해진 역할에만: 재생 버튼, 진행 막대, 선택된 칩, 지금 재생 중 표시. 장식에 쓰지 않는다.
- 그림자 대신 면 단계(base → raised → overlay)와 1dp line.subtle 로 깊이를 표현한다.
- 앱 크롬에 배경화면 동적 색(dynamicDarkColorScheme)을 쓰지 않는다. 색의 출처는 토큰과 앨범 아트 둘뿐이다.
- 다크 테마만 만든다 (결정됨). 시스템이 라이트여도 다크로 그린다.
- status.* 는 오류·오프라인 같은 상태 표시에만 쓰고 강조로 쓰지 않는다. 저장 완료 같은 성공 표시는 모노(흰 아이콘 + 문구)로 한다.

## Tokens — Album-art color (dynamic)

아트 seed는 기존 플레이어 내부 표면 색에만 사용한다. 전체 플레이어 배경은 Phase 2-D3 앰비언트 렌더러가 소유한다. 강조색은 만들지 않는다(강조는 항상 모노). 전체 Material 색 체계를 만들지 않는다. 애매하면 아트 색을 끄고 모노(bg.base)로 둔다.

| 토큰 | 만드는 법 (HCT 기준) | 쓰는 곳 |
|---|---|---|
| art.surface | seed 의 hue 유지, chroma 최대 12, tone 14–18 (거의 검정에 색이 살짝 비치는 정도) | 내부 표면 및 단색 fallback |
| art.surfaceRaised | art.surface 의 tone +6 | 플레이어 안의 칩, 대기열 시트 |

대비 한도 (만든 뒤 반드시 검사하고, 못 넘으면 보정한다)
- text.primary(#FFFFFF 계열) on art.surface: 4.5:1 이상 → tone 을 낮춰서 맞춘다. 실측: tone 20 근처 갈색·남색에서 13–15:1.
- 비활성 가사 줄 = text.primary 불투명도 68%(ambient.lyricInactive). 앰비언트 위에서 4.5:1 이상을 목표로 한다. 읽기·번역·백보컬도 이 텍스트 하한을 적용한다.
- accent(흰색) on art.surface: 3:1 이상 (아이콘·막대 기준). tone 18 이하에서는 항상 넘는다.
- 회색 아트 (seed chroma 8 미만), 추출 실패, 또는 설정에서 끔: art.surface = bg.base, art.surfaceRaised = bg.raised.
- 미니 카드는 떠 있는 카드다. 접힌 화면 56dp, 펼친 화면 64dp, 모서리 Radius.l(12dp), 그림자·테두리 없음. 좌우 8dp. 접힌 화면에서는 탭 위 8dp, 펼친 화면에서는 레일 오른쪽 내용의 오른쪽·아래 8dp(최대 폭 400dp). 안: 아트, 제목(흘러가도 됨)/아티스트, 재생·일시정지, 다음. 재생·일시정지·다음은 전체 플레이어와 같은 채운 글리프(채운 삼각형, 채운 일시정지 막대, 채운 다음 삼각형 + 2px 막대)이고 더 작다. 이전 버튼은 없다. 바탕은 아트의 선명한 색(채도 약 55% 이하, 흰 제목·아티스트가 4.5:1 이 될 때까지 어둡게. 회색 아트는 중립 어두운 회색). 그 위에 아트를 세게 블러해 20% 투명도로 깐다(`MiniCardBlurAlpha`, 기기에서 본 뒤 고친다). 대비는 가장 밝은 경우(흰색 20%를 바탕 위에 얹은 색)로 검사한다. 애니메이션 줄이기거나 API 31 미만이면 블러 없이 단색. 곡이 바뀌면 색과 블러가 400ms에 함께 바뀌고, 애니메이션 줄이기는 즉시. 진행은 카드 아래 끝 2dp 선(트랙 흰색 24%, 채움 흰색). 배경 채우기 진행은 미니 카드에서 뺀다. 누르거나 위로 밀면 전체 플레이어. 왼쪽으로 밀면 다음 곡, 오른쪽으로 밀면 이전 곡이다(기준 Space.xl, 24dp. RTL은 반대). 애니메이션 줄이기면 제목 슬라이드는 없다.

전환
- 곡이 바뀌면 400ms 동안 이전 색에서 새 색으로 교차 전환. 튀는 스프링 없음.
- 시스템 "애니메이션 줄이기"가 켜져 있으면 즉시 바꾼다.
- 일반 페이지는 단색 배경을 유지한다. 전체 플레이어의 Phase 2-D3 앰비언트 광원만 예외로 허용한다. 글래스 효과를 추가하지 않는다.

## Tokens — Typography

글꼴: Pretendard (OFL, 무료). 일본어 가사는 Pretendard JP, 그 밖의 문자는 시스템 폰트로 대체.
숫자(시간, 곡 수)는 tnum(고정폭 숫자)을 켠다.

| 토큰 | 크기/행간 (sp) | 굵기 | 쓰는 곳 |
|---|---|---|---|
| display | 32/40 | Bold 700 | 탭 첫 화면 제목 (홈, 검색, 보관함) |
| title.l | 24/32 | Bold 700 | 전체 플레이어 곡 제목, 앨범·아티스트 페이지 제목 |
| title.m | 20/28 | SemiBold 600 | 선반(섹션) 제목, 시트 제목 |
| title.s | 16/22 | SemiBold 600 | 목록 행 제목, 미니 플레이어 제목, 타일 제목 |
| body | 15/22 | Regular 400 | 본문, 설명, 상태 화면 문구 |
| body.s | 13/18 | Regular 400 | 아티스트·부제, 메타 정보 |
| label | 12/16 | Medium 500 | 칩, 버튼 안 작은 글자, 재생 시간 (tnum) |
| lyrics | 26/34 (Compact), 32/42 (Medium 이상) | Bold 700 | 모든 가사 줄 (현재/비활성 같은 크기) |
| lyrics.sub | 15/22 | Medium 500 | 읽는 법, 번역 줄 |

규칙
- 이 9개 외의 크기를 만들지 않는다. Emphasized 변형, lerp 로 만든 중간 크기는 쓰지 않는다 (전환 애니메이션 중간값은 예외).
- 현재 가사 줄을 키우거나 굵게 바꾸지 않는다. 밝기만 바꾼다 (줄 높이가 흔들리지 않게).
- 자간: 24sp 이상은 -0.2sp, 그 아래는 0.
- 제목은 한 줄 + 말줄임. 미니 플레이어 및 전체 플레이어 곡 제목은 marquee 허용. 전체 플레이어는 한 바퀴 돌아 시작 위치에 도달하면 잠시 멈추고 부드럽게 출발·감속한다. 애니메이션 줄이기는 한 줄 말줄임.

## Tokens — Spacing & Shapes

간격 (ui/theme/Layout.kt 의 Space, 4dp 단위)

| 토큰 | 값 | 쓰는 곳 |
|---|---|---|
| Space.xs | 4dp | 아이콘과 글자 사이 |
| Space.s | 8dp | 행 안 요소 사이, 칩 사이 |
| Space.m | 12dp | 타일 아트와 제목 사이 |
| Space.l | 16dp | Compact 페이지 여백, 행 좌우 패딩 |
| Space.xl | 24dp | Medium 이상 페이지 여백, 플레이어 블록 사이 |
| Space.xxl | 32dp | 선반과 선반 사이 |
| Space.xxxl | 48dp | 페이지 첫 제목 위, 빈 상태 위아래 |

크기 (ui/theme/Tokens.kt 의 Size)
- 터치 영역 최소 48dp. 아이콘 24dp, 큰 재생 버튼 72dp(원), 미니 플레이어 높이 64dp. 노래/동영상 스위치 아이콘만 Size.mediaSwitchIcon(기본 아이콘의 90%, 21.6dp).
- 행 아트 48dp, 행 높이 64dp. 선반 타일 아트 144dp (Compact) / 168dp (Medium 이상).
- 플레이어 아트: 가로 여백을 뺀 폭, 최대 480dp. 가사 헤더 아트 48dp.
- 내용 최대 폭 600dp (Medium 이상에서 가운데 정렬).

모양 (ui/theme/Tokens.kt 의 Radius)

| 토큰 | 값 | 쓰는 곳 |
|---|---|---|
| Radius.s | 4dp | 행 아트, 작은 썸네일 |
| Radius.m | 8dp | 타일 아트, 입력칸 |
| Radius.l | 12dp | 전체 플레이어 아트, 미니 플레이어, 카드 |
| Radius.xl | 16dp | 시트 위쪽 모서리, 다이얼로그 |
| Radius.full | 50% | 칩, 재생 버튼, 채널 아바타 |

- 아바타 모양 (사용자 결정, 일부러 YouTube 관례와 반대): 아티스트 = 둥근 네모(행 Radius.l, 타일·헤더 Radius.xl), 채널 = 원(Radius.full). 앨범·재생목록은 Radius.s/Radius.m 이라 아티스트와는 모서리 크기로만 갈린다. 캐릭터·보컬 신스·성우도 지금은 아티스트 모양을 쓴다(Open questions 참고).
- 테두리: 1dp line.subtle 만. 그림자(elevation)는 쓰지 않는다.
- MaterialShapes(쿠키·꽃 모양), 모양이 바뀌는 버튼, 28dp 같은 큰 둥근 모서리를 쓰지 않는다.

## Tokens — Motion

| 토큰 | 값 | 쓰는 곳 |
|---|---|---|
| Motion.press | 100ms | 눌림 표시 |
| Motion.short | 200ms, easing (0.2, 0, 0, 1) | 칩 선택, 아이콘 전환, 페이드 |
| Motion.medium | 300ms, easing (0.2, 0, 0, 1) | 시트, 페이지 이동, 플레이어 열고 닫기 |
| Motion.color | 400ms, linear | 아트 색 전환 |
| Motion.lyrics | 450ms, easing (0.2, 0, 0, 1) | 현재 줄로 스크롤 |

- 움직임은 기능이 있을 때만: 아트가 미니 플레이어에서 전체 플레이어로 이어지는 shared element, 손가락을 따라오는 드래그, 가사 스크롤.
- 오버슈트하는 스프링(MotionScheme.expressive), 누르면 폭이 늘어나는 버튼, 반짝임·맥동 효과 금지.
- 애니메이션 줄이기 설정을 따른다: 이동 대신 페이드, 색은 즉시.

## Components

각 공통 UI 컴포넌트는 `:designsystem`의 `ui/components` 에 하나만 둔다. 화면에서 새로 만들지 않는다. `:app`은 업무 로직과 화면 조합, `:ui-catalog`는 동일 구현의 독립 실행 예제를 소유한다.

- 하단 탭 (Compact, 폭 500dp 미만): 아이콘 + 라벨 (홈, 검색, 보관함). 선택된 탭은 글자·아이콘만 text.primary, 나머지는 text.secondary. 알약·밑줄·다른 표시는 없다. 탭 막대에 단색 배경과 위 구분선을 두지 않는다. 미니 카드 위 80dp에서 투명으로 시작해 카드 위 끝에서 bg.base가 되고, 그 아래 탭과 제스처 영역은 bg.base다. 선택 안 된 탭은 그 위에서 읽히게 text.secondary. 내용은 카드와 탭을 지나 끝까지 스크롤되도록 아래 여백을 둔다. 계정은 지금처럼 홈 오른쪽 위.
- 전체 플레이어: AmbientBackdrop (Phase 2-D3). 위: 접기 버튼, 노래/동영상 스위치, 더보기. 스위치는 사용자 제공 YouTube Music 참고 이미지처럼 단일 알약에 헤드폰·동영상 아이콘, 현재 재생 매체를 표시하고 반대 매체가 없으면 전체 비활성. 가운데: 아트(Radius.l), 일시정지 시 90%. 아래: 제목(title.l) + 아티스트(body, text.secondary) + 저장 버튼(동그라미 +, 아래 "재생목록에 추가"), 진행 막대, 재생 조작 한 줄(셔플 · 이전 · 재생 · 다음 · 반복), 맨 아래 줄: 가사 · 취침 타이머 · 대기열(아이콘 버튼 3개, Phase 2-6 목표). 공유는 더보기에서 제공한다. 기존 버튼은 해당 단계까지 유지한다.
- 진행 막대: 평소 4dp(Size.playhead), 잡으면 8dp(Size.playheadPressed). 둥근 끝, 잡는 손잡이 없음, 터치 영역 48dp. 재생된 부분 accent, 남은 부분 ambient.track(동적 배경이 비치는 흰색 50%, 길이 미확인 25%). 시간은 label(tnum) 양 끝. 왼쪽 경과 시간은 고정, 오른쪽 시간은 누르면 전체 길이(기본)와 음수 남은 시간이 전환되며 드래그 미리보기에도 반영한다. 선택은 기존 AppSettings에 보관하며 곡/화면 전환으로 초기화하지 않는다. 길이 미확인은 --:-- 및 전환 비활성. 현재 곡에서 드래그 중 위치를 미리 표시하고 놓을 때만 실제 탐색. 곡·매체 변경 또는 취소 시 이전 탐색을 새 곡에 적용하지 않음. 접근성에서 진행 범위/위치 조작 제공.
- 재생 조작: 시안 controlsHTML의 5개 버튼은 공간이 충분할 때 좌우 끝까지 균등 간격(space-between). 셔플·반복 24dp 아이콘/48dp 터치, 이전·다음 32dp 아이콘(Size.transportIcon)/56dp 터치(Size.transportSkipTouch), 재생·일시정지 32dp 아이콘/72dp 터치. 셔플·반복 비선택은 text.tertiary, 선택은 accent. 누르는 동안 재생 버튼 96% 크기(Motion.press). 좁은 두 칸에 표준 조작부가 들어가지 않으면 두 칸 아래로 옮긴다(Phase 2-3). 재생 버튼만 채움(accent 흰 원 72dp, 아이콘 bg.base). 그 안의 재생은 채운 삼각형이고, 일시정지는 채운 막대다(Lucide pause의 닫힌 막대). 다른 곳의 일시정지는 선. 전체 플레이어의 이전·다음은 Lucide의 닫힌 도형을 채운다(72dp 재생과 같고, YouTube Music과 비슷하다). 미니 플레이어와 다른 화면의 이전·다음은 선. 셔플·반복은 선. 버튼 그룹 모양 변형 없음.
- 아이콘: Lucide(`lucide-static`, ISC. Feather에서 온 글리프는 MIT. 고지는 `third_party/lucide/NOTICE`). 쓰는 것만, 24dp, 선 2px, 둥근 끝·이음, `LocalContentColor`로 칠한다. Material 아이콘은 쓰지 않는다.
- 가사: 왼쪽 정렬, lyrics 토큰, 현재 줄 text.primary, 나머지 ambient.lyricInactive(68%). 블러 없음. 줄마다 side(left/right)를 따르고, 값이 없으면 왼쪽 정렬. 현재 줄은 위에서 1/3 지점. 줄을 누르면 그 위치로 이동. 손으로 스크롤하면 3초 동안 따라가기 멈춤 + "현재 줄로" 버튼. 화면 위아래 10% 페이드는 허용(내용 가림 방지용, 장식 아님). 자세한 규칙은 아래 "가사 그리기 규칙".
- 가사 헤더: 작은 아트 + 제목/아티스트 + 좋아요. 표시할 것이 있을 때만 그 아래 한 줄에 상태 라벨(작은 테두리 라벨: "AI 미확인", "시간 정보 없음"). 가사 영역에는 더보기 버튼을 두지 않는다.
- 더보기는 화면마다 하나: 플레이어는 오른쪽 위 세로 ⋮ 하나만 쓴다. 그 시트 맨 위(그립 바로 아래)에 "가사 >" 행을 둔다. 이 행은 플레이어에서 연 ⋮ 시트에만 있다. 그 아래 곡 동작(다음에 재생, 대기열 끝에 추가, 좋아요, 아티스트로 이동, 앨범으로 이동, 곡 정보). "가사 >"를 누르면 한 단계 들어가 가사 설정이 나온다.
- 재생목록에 추가 (사용자 결정 v6, Spotify 흐름을 모노로):
  - 자리: 재생 화면에서만, 제목 옆 하트를 동그라미 + 버튼 하나로 바꾼다(접은 화면 가사 보기의 작은 머리, 펼친 화면 왼쪽 칸 모두). 미니 플레이어와 곡 목록 ⋮ 시트(좋아요 행)는 그대로.
  - 버튼 상태: 어디에도 저장 안 됨 = 선 동그라미 안 +(text.primary). 좋아요 표시한 곡이나 내 재생목록 하나라도 들어 있음 = 흰 원(accent) 채움 + 어두운 체크(bg.base). 초록 같은 색 없음.
  - 처음 누르기: 곡을 바로 "좋아요 표시한 곡"에 넣고, 버튼이 저장 상태로 바뀌고, "저장 위치" 시트가 반 높이(약 52%)로 열린다. 이미 저장된 곡이면 넣지 않고 시트만 연다.
  - 반 높이 시트: 제목 "저장 위치"(title.m) + 오른쪽 "+ 새 재생목록" 글자 버튼. 첫 행 = 좋아요 표시한 곡(하트 썸네일), 그 아래 내 재생목록. 행 = 목록 행 64dp: 썸네일 48dp(곡 4개 이상이면 2×2 아트 콜라주, 아니면 첫 곡 아트 하나) + 이름(title.s) + "곡 N개"(body.s, tnum) + 오른쪽 상태 표시(동그라미 + / 흰 원 체크, 24dp 아이콘, 누르는 자리 40dp 이상). 행 전체가 누르는 자리(role=checkbox).
  - 전체 높이: 손잡이를 위로 끌거나 누르면(또는 찾기 칸에 글자를 넣으면) 거의 전체 높이로. 취소/완료 버튼 없음(누를 때마다 바로 반영). 좋아요 표시한 곡은 찾기 칸 위에 고정, 그 아래 "재생목록 찾기" 칸 + 정렬 글자 버튼(지금 정렬 이름 표시). 정렬 버튼을 누르면 시트 안에서 한 단계 들어가 "정렬": 최근 추가(기본) / 이름순 / 최근 재생, 고른 것에 체크, 고르면 바로 돌아온다(사용자 결정 v7). 정렬은 저장된 묶음과 나머지 묶음 안에서 각각 적용. 아래로 끌면 반 높이 → 한 번 더 끌면 닫힘. 높이 바뀜은 Motion.medium.
  - 행 누르기: 그 자리에서 바로 넣거나 빼고 곡 수가 바로 바뀐다. 누르는 동안 행 순서는 움직이지 않는다.
  - 알림(사용자 결정 v7): 넣을 때마다 "○○에 추가했어요", 뺄 때마다 "○○에서 뺐어요" 스낵바(처음 + 를 눌러 좋아요 표시한 곡에 들어갈 때도). 시트 위에 뜨는 스낵바는 시트 면(bg.overlay)과 구분되게 반전(accent 바탕 + bg.base 글자), 시트 아래쪽 Space.l 위. 오른쪽에 "되돌리기" 글자 버튼(사용자 결정 v8): 누르면 그 한 번의 변경만 되돌린다(처음 + 로 좋아요 표시한 곡에 들어간 것 포함). 재생 화면 버튼 상태와 곡 수도 함께 맞춘다. 시트가 열려 있으면 시트도 그대로 열린 채 갱신.
  - 새 재생목록(사용자 결정 v7, 빈 이름 칸·버튼 문구는 v8 에 확정): "+ 새 재생목록"을 누르면 시트 안에서 한 단계 들어가 "새 재생목록": 이름 입력 칸(빈 칸으로 시작, 미리 채우지 않음, 자리표시 "재생목록 이름", 최대 150자) + 안내 "만들면 ‘곡 이름’이 바로 들어가요." + "만들고 추가" 버튼(이름이 비면 비활성, Enter 로도). 만들면 재생목록을 만들고 지금 곡을 넣고, 저장 위치로 돌아가 저장된 묶음 맨 위에 체크된 채 보이며, "○○을 만들고 추가했어요" 알림(조사는 받침에 맞춤). 이 알림의 되돌리기는 새로 만든 재생목록까지 지운다(사용자 결정 v8). 목록에서 그 행이 사라진다.
  - 다시 열기: 시트를 열 때 순서를 한 번 정한다. 좋아요 표시한 곡(고정) → 이 곡이 들어 있는 재생목록 묶음 → 구분선(1dp line.subtle) → 나머지.
  - 모든 곳에서 빼면 재생 화면 버튼이 다시 동그라미 + 로 돌아간다. 시트는 열린 채 둔다(사용자 결정 v7).
  - 자리 제한(사용자 결정 v7): 재생목록에 추가는 재생 화면에만. 곡 목록 ⋮ 시트에는 넣지 않는다.
  - 펼친 화면(사용자 결정 v7): 바닥 시트가 아니라 오른쪽 칸 자리에 뜬다(둥근 모서리·손잡이·스크림 없음, 플레이어 면 색, 늘 전체 모양으로 찾기·정렬 보임, 제목 줄 오른쪽에 닫기 X). 가사·대기열 칸이 열려 있으면 그 자리를 잠깐 덮고, 닫으면 원래 칸이 다시 보인다. 칸이 없으면(플레이어 가운데) 플레이어가 왼쪽으로 가고 오른쪽에 열렸다가, 닫으면 다시 가운데로. 저장 위치는 기억하는 칸 상태(mpa.playerSide / 앱 DataStore)를 바꾸지 않는다. 알림도 그 칸 아래쪽에 뜬다(재생 조작을 가리지 않게).
  - 데이터: 좋아요 표시한 곡 = YouTube Music 좋아요, 재생목록 = 내가 만든 YouTube Music 재생목록(남이 만든 재생목록·믹스는 목록에 없음).
- Phase 2-4 결정: 플레이어 진입 시 원문 가사 미리 조회, 가사 화면·설정 단계가 같은 요청/결과를 공유한다. 재진입·재연결·재시도 및 곡 변경 시 기존 Candy 재검증을 유지하고, AI 생성은 가사 화면 또는 설정에 진입한 경우에만 기존 허용 조건으로 수행한다. 작동하는 메뉴만 표시: 다음에 재생/대기열 끝 추가는 2-5, 가사 정보/편집 링크는 3, 곡 정보/복수 아티스트 선택은 5에서 실제 기능과 함께 추가. 화질은 실제 영상 재생 중만 시트 내부 단계로 이동. 일반 목록의 ⋮와 기존 패널 조작은 변경하지 않는다.
- 시트 전체 동작(2-4): 앱의 네이티브 바닥 시트 제스처/중첩 스크롤을 사용한다. 아래에서 열리고, 그립/본문을 아래로 끌어 닫을 수 있으며, 짧은 드래그는 원위치. 스크롤 가능한 본문은 먼저 스크롤하고 위 끝에서 남은 아래 방향 드래그를 시트가 받는다. 스크림/루트 뒤로/행 선택은 아래로 숨긴 다음 제거 또는 실제 동작 실행. 최대 높이 86%, 접힘은 전체 폭, 펼침은 440dp/하단 24dp(안전 영역 기준), 그립과 하위 단계 제목은 스크롤 밖에 둔다. Phase 2-5에서 계정·아티스트의 AppSheet와 같은 AppSheetSurface/SheetMetrics로 통합한다. 향후 저장 위치 반 시트는 기존 별도 Phase 4 결정대로 구현한다.
- 시트 단계 이동(SheetStack): 시트 안에서 한 단계씩 들어간다. 들어간 단계 맨 위 = 뒤로 버튼(48dp, 아이콘 왼쪽 끝이 시트 여백에 맞게 padding 12dp) + 제목(title.m). 들어갈 때 오른쪽에서 32dp 밀려 들어오며 페이드(Motion.medium), 뒤로는 반대. 애니메이션 줄이기면 즉시. 바깥 스크림을 누르면 단계와 상관없이 닫힌다.
- 가수 시트(가사 아바타를 누르면): 가수마다 프로필(둥근 네모 64dp, Radius.l) + 이름(title.m) + 종류·CV 한 줄(body.s, 캐릭터는 "캐릭터 · CV. 성우"). 여럿이 함께 부르는 구간이면 제목 "부르는 사람" 아래 가수별로 쌓는다. 그 가수에 ytm_artist_id 가 있을 때만 "아티스트 화면으로 >" 테두리 버튼(가득 폭)을 두고, 누르면 그 YouTube Music 아티스트 화면을 연다. id 가 없으면(캐릭터·보컬 신스에 흔함) 프로필과 이름만 보이고 버튼은 숨긴다(안내 문구 없음).
- 가사 설정 단계(⋮ → 가사): 한글 발음 보기 · 번역 보기 스위치(값 저장, 가사 없음/조회 중이면 비활성. AI 차단 시 사람 작성 발음·번역의 실제 존재 여부에 따라 각각 허용) / 구분선 / 가사 복사 / 가사 정보 > / 사이트에서 고치기(바깥 링크). 정보 시트 및 실제 Candy 곡 UUID가 필요한 링크는 Phase 3 계약 검증 후 추가.
- 가사 정보 시트: 사이트의 구조와 데이터만 가져오고 모양은 앱 컴포넌트로 그린다. 제목(title.m) + 곡·아티스트 한 줄(body.s) → AI 안내 상자(있을 때만, 테두리 1dp line.subtle, Radius.m, padding Space.m) → 섹션 "크레딧" / "가사 출처" / "이용 조건". 섹션 제목 title.s, 섹션 사이 Space.l. 행은 모두 정보 행. 맨 아래 고정 영역(위 구분선 1dp)에 "사이트에서 고치기" 테두리 버튼 하나(가득 폭). AI 미확인 표시, 가사 맨 아래 출처 줄을 누르면 바로 이 시트(뒤로 없음), ⋮ → 가사 → 가사 정보로 오면 뒤로가 있다.
- 정보 행(InfoRow): 목록 행과 같은 좌우 여백(--margin)과 간격. 최소 56dp, 위 = 값(body, text.primary), 아래 = 라벨(body.s, text.secondary). 누를 수 있으면 오른쪽에 24dp 아이콘(화면 이동 = 꺾쇠, 바깥 링크 = 링크 아이콘). 크레딧은 "이름 / 역할 · 원어 이름", 출처는 "출처 이름 / 가사를 가져온 곳"과 "N판 / 마지막 확인 날짜". 이용 조건은 한 줄 행(48dp): 왼쪽 항목, 오른쪽 값(body, text.secondary). 칩·색으로 허용/금지를 나누지 않는다(모노). 곡 정보 화면도 같은 행을 쓴다(섹션 제목만 선반 제목 title.m).
- 아티스트 탭: 플레이어·가사 헤더의 아티스트 이름은 버튼. 한 명이면 바로 아티스트 화면, 여럿이면 고르는 시트.
- 타일 그리드(보관함): 종류가 섞여도 모든 타일 크기가 같고 모양만 다르다. 칸 폭은 똑같이 나눈다(minmax(0, 1fr)): 긴 제목이 칸을 넓히지 않는다. 아트는 칸 폭 가득 정사각, 채널 원도 네모와 같은 폭. 글자는 모두 왼쪽 정렬, 제목 최대 2줄 + 종류/만든 사람 1줄. Compact 3칸, Medium 이상 auto-fill(최소 112dp, Fold 8 안쪽에서 약 6칸). 간격 Space.l(세로)·Space.m(가로). 줄의 타일 위쪽을 맞춘다.
- 사실 목록(Facts): 왼쪽 라벨(body.s, text.secondary, 폭 96dp 고정) + 오른쪽 값. 아티스트 화면의 "가사 사이트 정보"에만 쓴다. 크레딧·출처·이용 조건은 정보 행.
- 대기열: 접힌 화면은 플레이어 내부, 펼친 화면은 오른쪽 칸(Phase 2-3). 다음 목록 구조와 편집은 Phase 2-5 목표. 맨 위 "지금 재생 중" 1행, 그 아래 "다음 곡 · 출처 이름". 각 행: 드래그 손잡이(오른쪽), 옆으로 밀어 삭제 + 실행 취소 스낵바. 상단 조작: 셔플, 반복, 수면 타이머, 편집(여러 곡 선택 → 다음에 재생/삭제).
- 목록 행(SongRow): 아트 48dp(Radius.s) + 제목(title.s) + 부제(body.s, text.secondary) + 더보기. 지금 재생 중이면 아트 위에 막대 아이콘을 겹치고 제목을 SemiBold 로 (색은 그대로 모노). 행 사이 간격 없음, 묶음 카드(segmented) 없음.
- 타일(Tile): 아트(Radius.m, 아티스트는 둥근 네모 Radius.xl, 채널은 원) + 제목 최대 2줄 + 부제 한 줄, 왼쪽 정렬. 카드 배경 없음. 홈 선반, 아티스트 화면, 보관함 그리드가 같은 타일을 쓴다(선반은 폭 144/168dp 고정, 그리드는 칸 폭). 동영상 타일은 16:9 아트.
- 선반(Shelf): title.m 제목 + 오른쪽 "모두 보기" 텍스트 버튼, 가로 스크롤. 선반 사이 Space.xxl.
- 칩(필터): 높이 32dp, Radius.full, 선택 = text.primary 채움 + bg.base 글자, 비선택 = bg.raised.
- 상단 바: 탭 첫 화면은 display 제목이 스크롤하면 작은 바(title.s)로 접힘. 상세 페이지는 뒤로 + 제목(스크롤 후 표시).
- 버튼: 주 버튼(채움, accent)은 화면당 하나 (예: 앨범의 재생). 보조는 테두리 1dp, 그 밖은 텍스트 버튼. 라벨은 동사로 ("재생", "셔플", "다시 시도").
- 시트·메뉴: bg.overlay, 위 모서리 Radius.xl, 손잡이 표시. 메뉴 항목 높이 48dp. 다이얼로그도 bg.overlay, 모서리 Radius.xl(16dp).
- 스낵바: bg.overlay, body 글자, 동작 하나(실행 취소). 4초.

## Required states

모든 화면은 아래 상태를 갖춘다. 같은 상태는 같은 컴포넌트(States.kt)로 그린다.

| 상태 | 규칙 |
|---|---|
| 처음 사용 | 이 화면이 무엇을 하는지 한 줄 + 다음 행동 버튼 하나 (예: 보관함 비었음 → "검색에서 곡 찾기") |
| 비어 있음 (필터·검색) | 필터나 검색어 때문이라고 말하고 "필터 지우기"/"다른 검색어" 제안 |
| 불러오는 중 | 내용 모양의 자리표시자(행 = 48dp 사각 + 두 줄 막대, 선반 = 타일 3개). 전체 화면 스피너 금지. 3초 넘으면 무엇을 하는지 문구 |
| 일부만 실패 | 성공한 선반은 보여 주고, 실패한 선반 자리에만 한 줄 + "다시 시도" |
| 오류 | 무엇이 안 됐는지 쉬운 말 + 할 수 있는 일 + 버튼. 오류 코드 노출 금지. 로그인 필요면 "로그인" 버튼 |
| 오프라인 | 화면 위 얇은 배너 "오프라인 · 저장된 곡만 재생할 수 있어요". 이미 불러온 내용은 그대로 두고, 연결되면 자동 새로고침 |
| 재생 불가 곡 | 행을 흐리게(text.tertiary) + 이유 한 줄, 누르면 건너뛴다고 알림 |
| 가사 없음 | 플레이어 가사 자리에 "이 곡은 가사가 없어요" + 출처 확인 결과 한 줄. 가사 버튼은 비활성 대신 그대로 두고 이 화면을 보여 준다. 아래에 "사이트에서 가사 만들기"(바깥 링크) |
| 가사 완전 차단 | (서버 404 `lyrics_blocked`) Candy 가사만 보여 주지 않는다. YouTube Music·LRCLIB에 가사가 있으면 그것을 보여 준다. 그 응답을 받으면 기기에 남아 있던 Candy 가사는 지우고 다시 보여 주지 않는다. 다른 출처도 없으면 가사 없음과 같은 빈 화면 |
| AI 차단 | (ai: "blocked") 가사는 그대로 보여 주고, 위에 안내 한 줄 "이 곡은 원작자 요청으로 AI 발음·번역을 쓰지 않아요". 발음·번역 스위치 비활성 |
| 시간 없는 가사 | 줄 싱크 없이 정적 목록. 현재 줄 강조·따라가기 없음, 헤더에 "시간 정보 없음" |
| 가사 찾는 중 | 지금 단계 한 단어(예: "candy에서 찾는 중") + 작은 진행 표시. 플레이어 조작은 계속 쓸 수 있음 |
| 성공 | 그 자리에서 짧게 (하트 채워짐, 스낵바 "보관함에 저장했어요" + 실행 취소) |
| 긴 글자 | 일반 제목·아티스트 한 줄 말줄임, 길게 누르면 전체. 미니 플레이어 및 전체 플레이어 제목은 위 marquee 규칙. 전체 플레이어의 제목 탭(앨범 이동)·아티스트 탭 유지. 아트 없음 = bg.raised 사각 + 음표 아이콘(그라데이션 없음) |
| 많은 항목 | 페이지 단위로 이어서 불러오기, 끝에서 실패하면 그 자리에 "다시 시도" 행 |
| 바쁜 동작 | 버튼 안에 작은 진행 표시 + 두 번 누르기 방지 |

## Layout & foldables

창 폭은 500dp 미만이면 Compact, 500–839dp이면 Medium, 840dp 이상이면 Expanded다. Medium과 Expanded에는 레일과 선택적으로 열 수 있는 플레이어 오른쪽 칸이 있다. 커버 화면 가로는 따로 나누지 않는다.

Galaxy Z Fold8의 450dpi 설정에서 확인한 전체 논리 화면은 접힘 444×701dp, 펼침 870×657dp다. 플레이어는 시스템 인셋을 적용한 가용 영역에서 배치한다. 522×463dp는 좁은 창 검증에 쓴다.

- Compact (500dp 미만, Fold 8 커버): 한 열. 떠 있는 미니 카드 + 하단 탭. 페이지 여백 16dp. 가로 여유가 적으므로 선반 타일 144dp, 아트는 폭에 맞춤.
- 500dp 이상: 왼쪽 레일, 하단 탭 없음. 미니 카드는 레일 오른쪽 내용의 오른쪽 아래. 그 뒤에 짧은 그라데이션. 스낵바는 카드 바로 위, 오른쪽에 맞춘다. Compact의 스낵바는 카드 바로 위. 페이지 여백 24dp, 내용 최대 600dp. Now Playing 띠는 없다.
- 펼친 상태의 전체 플레이어: 옆 칸(가사·대기열)은 필수가 아니다(사용자 결정 v4). 500dp 이상이면 이 옆 칸을 쓴다. 옆 칸이 닫혀 있으면 플레이어(아트, 제목, 진행 막대, 재생 조작)가 화면 가운데에 혼자 온다(폭 최대 520dp). 맨 아래 줄의 가사·대기열 버튼을 누르면 플레이어가 왼쪽으로, 그 칸이 오른쪽에 열린다(시트로 덮지 않음). 아래 버튼과 오른쪽 위 탭은 같은 선택을 공유하되, 아래 버튼은 다시 누르면 칸을 닫고 가운데로 돌아온다(기존 v4 합의 재확인). 오른쪽 위 탭은 같은 항목을 다시 눌러도 유지하고 다른 항목으로 전환만 한다. 가사가 없는 곡은 가사 칸 안에 안내를 표시한다. 하단 패널 버튼이 없는 좁은 두 칸에서만 오른쪽 위 닫기(×)를 유지한다. 두 칸 사이에 구분선을 두지 않는다(사용자 결정 v5, 여백으로만 나눔). 경첩 위에는 글자·버튼을 두지 않는다. 마지막 상태(가사 / 대기열 / 없음)를 기억해서 다음에 플레이어를 열면 그대로 연다. 앱은 `AppSettings`의 `settings`에 `mpa.playerSide`로 저장한다(없음 / 가사 / 대기열). 목업은 localStorage `mpa.playerSide`. 처음에는 없음.
- 목업에는 경첩 세로선을 그리지 않는다(레일과 헷갈림, 사용자 결정 v4).
- 펼친 상태의 보관함·검색은 목록 | 상세 두 칸(목록 최대 400dp)을 쓸 수 있다. 홈은 한 칸 + 넓은 선반.
- Expanded(840dp 이상)도 위와 같은 넓은 틀이다. 레일 + 페이지, 전체 플레이어는 옆 칸.
- 반쯤 접힘 (Flex 모드, Phase 2-7로 이관 — 사용자 결정 2026-12-03): WindowInfoTracker 의 FoldingFeature 가 HALF_OPENED 이면 경첩 방향을 따라 플레이어를 나눈다. 세로 경첩(책처럼 세움)이면 위의 두 칸 배치, 가로 경첩(탁자에 세움)이면 위 = 아트 + 현재 가사, 아래 = 제목, 진행 막대, 재생 조작.
- 접힌 플레이어에서 대기열을 열면 위쪽 아트와 곡 정보 자리에 대기열이 들어가고 아래 재생 조작을 계속 쓸 수 있다. 접힘과 펼침 모두 출처 두 줄을 다음 곡 목록의 시작선에 맞춘다.
- 펼친 두 칸에서 플레이어 칸에 280dp 조작부가 들어가지 않으면 진행 막대와 재생 조작을 두 칸 아래에 놓는다. 아트와 영상은 남은 영역에서 각각 정사각형과 16:9 비율을 유지한다.
- 접고 펼쳐도 탭, 화면·가사·대기열의 스크롤 위치, 열려 있던 가사·대기열을 유지한다. 가사의 수동 읽기 위치와 자동 따라가기 재개 시간은 같은 곡·원문 문서에서 보존하고, 다른 곡/문서는 새로 시작한다. 보존은 UI 상태에만 적용하며 Candy 조회·차단 재검증 정책을 우회하지 않는다.

## 가사 그리기 규칙 (candy 포맷 3)

- 글자 조각 {글자|발음}: 한글 발음은 해당 낱말 바로 아래 작게(11–12sp, 현재 줄과 같은 색 80%). 발음 없는 조각은 빈 줄 높이를 맞춘다.
- 낱말 싱크(words 가 있으면): 현재 줄 안에서 지나간 낱말부터 text.primary 로 밝아진다. 채우기 애니메이션·글로우 없음, 낱말 단위로 바로 바뀜. 없으면 줄 단위.
- 번역(tr): 줄 아래 body.s, text.secondary. 배경 보컬(bg): 줄 아래 더 작고 옅게, 괄호.
- 레일: 가사 영역 양쪽에 위에서 아래로 내려가는 세로선 1dp(line.strong)를 둔다. 아바타 칸(28dp)의 가운데를 지나고, 아바타가 이 선을 따라 움직인다(사이트 PreviewTab 의 Rail 과 같은 동작, 색·굵기만 앱 토큰).
- 가수 정보가 하나도 없는 곡(모든 줄의 singers 가 비어 있음): 레일과 양쪽 아바타 칸을 그리지 않고 가사가 전체 폭을 쓴다(사용자 결정 v4).
- 구간(run): 같은 singers·side 가 이어지는 줄 묶음. 가수 정보가 있는 곡에서는 양쪽 아바타 칸이 늘 자리를 지킨다(가사가 밀리지 않게). 가수 아바타(둥근 네모 28dp, 여럿이면 Space.xs 간격으로 세로로 쌓음)는 side 쪽 칸에만. 아바타 칸의 최소 높이 = 쌓인 묶음 전체 높이라서, 한 줄짜리 듀엣 구간도 그만큼 길어지고 다음 구간 아바타와 겹치지 않는다(v5). 묶음은 구간 아래로 삐져나가지 않게 아래쪽을 막는다.
- 아바타 위치: 묶음의 첫 아바타가 기준 줄의 첫 글자 줄(큰 가사 줄, 발음·번역 제외)의 세로 가운데에 온다. 기준 줄 = 지금 부르는 줄(구간이 부르는 중), 지나간 구간은 마지막 줄, 아직 안 온 구간은 첫 줄. 구간 밖으로 나가지 않는다. 기준 줄이 바뀌면 top 이 Motion.medium 으로 미끄러진다. 지금 구간이 아니면 ambient.lyricInactive. 시간 없는 가사는 첫 줄에 두고 밝게. 아바타를 누르면 가수 시트(Components 참고).
- 쉼: 앞 줄 끝에서 다음 줄 시작까지 5초가 넘으면 "(간주)" 같은 글자 줄을 만들지 않고 점 세 개를 둔다. 쉼 동안 점이 차례로 밝아진다.
- 맨 아래 한 줄: "출처 · 올린 사람 · 확인일" (text.tertiary). 누르면 가사 정보 시트.
- 가사 복사: ⋮ → 가사 단계에서. 발음·시간 표시는 빼고 원문(+번역 켜져 있으면 번역) 텍스트만.
- 앱에서 가사를 고치지 않는다. 고치기·만들기는 모두 candy.yuki.kr 로 가는 바깥 링크.

## 화면 구성 (v2)

- 아티스트 머리 + 위 막대 (사용자 결정 v5):
  - 배너는 엣지 투 엣지: 상태 표시줄과 위 막대 뒤까지 올라가 화면 맨 위 끝부터 채운다(사용자 결정 v6). 상태 표시줄 글자·아이콘은 배너 위에 그대로 남는다. 위 막대는 상태 표시줄 높이(WindowInsets.statusBars)만큼 아래에서 시작하고, 막대 배경이 나타날 때는 상태 표시줄 자리까지 같이 채운다. 배너는 정사각형 비율, 최대 440dp.
  - 배너 위 뒤로 버튼은 지금 그대로 둔다: 어둠 막·반투명 원 없음(사용자 결정 v6).
  - 배너 아래쪽 절반은 큰 이름 쪽으로 부드럽게 사라지는 마스크(검정 50% → 투명 100%). 딱 끊기는 가장자리 없음. 큰 이름(display)과 구독자 수는 마스크로 사라지는 부분 위에 겹쳐 놓는다.
  - 위 막대는 처음에 배경 투명 + 제목 없음(뒤로 버튼만). 큰 이름이 막대 밑으로 들어가기 시작하면(이름 위 끝 = 막대 아래 끝) 막대 배경(bg.base)과 작은 제목(title.s)이 함께 나타나고, 이름이 다 가려지면 완전히 보인다. 투명도는 스크롤 위치에 묶여 있어 따로 애니메이션이 없다(애니메이션 줄이기에서도 같음).
  - 앱에서는 LazyColumn 의 첫 항목 오프셋으로 0→1 값을 계산해 TopAppBar 배경·제목 alpha 에 쓴다.
  - 채널 화면은 지금처럼 배너 없이 원형 아바타 머리(사용자 결정 v6). 이 규칙을 쓰지 않고 평범한 막대 + 제목.
- 아티스트: YouTube Music 응답 구조 그대로. 배너 헤더(위 규칙, 제목, 구독자 수/설명) → 셔플·라디오·재생 → 서버가 주는 선반(노래 선반 + 캐러셀들, 제목도 서버 값) → 맨 아래 "가사 사이트 정보" 섹션(종류, 역할, 관계: 목소리·부른 사람·보이스뱅크·원작·소속·옛 이름, 다른 이름(언어), 공식 링크, 사이트에서 보기). 선반을 새로 만들지 않는다.
- 채널(아티스트가 아닌 채널): 원 아바타 + "채널" 라벨 + 이름 + 구독자 · 동영상 수 + 설명 + 구독 → 업로드한 동영상(16:9 행) → 재생목록.
- 재생목록: 큰 아트 + 제목 + 종류(재생목록/자동 재생목록/믹스) · 만든 사람 + 설명 + (내 재생목록이면 편집) + 셔플·재생 → 곡 목록.
- 앨범: 큰 아트 + 제목 + 아티스트(작은 둥근 네모 아바타) + "앨범 · 연도 · 곡 수" + 셔플·재생 → 번호 붙은 곡 목록 → 서버 캐러셀.
- 곡 정보: 아트 + 제목 → 아티스트(역할) → 수록 앨범 → 크레딧 → 가사 출처·조건 → 사이트에서 고치기.
- 보관함: 필터 칩 재생목록 · 아티스트 · 앨범 · 채널 · 노래(좋아요), 한 번에 하나(다시 누르거나 X로 해제). 오프라인 칩 없음. 정렬 시트(기본 최근 추가 / 최근 재생 / 이름순 / 만든 사람순). 목록·그리드 전환 버튼, 값 저장.

## 사이트(candy) 기능 → 앱 화면 대응

| 사이트·서버 데이터 | 앱에서 보이는 곳 |
|---|---|
| lines.text 의 글자·발음 조각 | 낱말 아래 한글 발음 (메뉴에서 끄기) |
| lines.words | 낱말 단위 밝아짐 |
| lines.tr / bg | 번역 줄 / 배경 보컬 줄 |
| lines.singers, side, cast(ref, voice), singers.image/name_ko | 구간 아바타, 좌우 배치, 아바타 누르면 이름(CV) |
| start/end (5초 넘는 쉼) | 점 세 개 |
| 시간 없는 가사 | 정적 목록 + "시간 정보 없음" |
| ai unchecked | 가사 위 작은 "AI 미확인" 라벨(누르면 가사 정보) + 가사 정보 시트 안내 상자 |
| ai: "blocked" | AI 차단 안내 + 발음·번역 스위치 비활성 |
| 404 lyrics_blocked | Candy 가사만 숨김(캐시 포함). 다른 출처의 가사는 그대로 |
| lyrics_source, source_url, checked_at | 가사 맨 아래 한 줄, 가사 정보 시트 "가사 출처" |
| lyrics_credits | 가사 정보 시트·곡 정보 "크레딧" |
| lyrics_terms, terms_extra | 가사 정보 시트 "이용 조건" 한 줄 행(항목 / 값) + 문장 |
| artists[] (곡의 아티스트) | 플레이어 아티스트 탭 → 아티스트 화면/고르는 시트 |
| 아티스트 카드 kind, role, aliases, relations, links, terms_url, logo | 아티스트 화면 "가사 사이트 정보" |
| ytm_artist_id | 사이트 아티스트와 YouTube Music 아티스트 연결 |
| 가사 편집·만들기(admin) | 앱에 없음. "사이트에서 고치기/만들기" 바깥 링크만 |

## Do's and Don'ts

Do
- 한 화면(또는 한 시트)의 모든 행·제목·버튼은 같은 좌우 여백(--margin: 화면 16/24dp, 시트 24dp)에 맞춘다. 화면마다 따로 들여쓰지 않는다.
- 토큰만 쓴다. 새 색·크기·모서리가 필요하면 먼저 이 파일에 추가한다.
- 아트와 가사를 가장 크게, 크롬을 가장 조용하게.
- 화면마다 사람이 하려는 일 하나를 정하고, 그 행동을 가장 쉽게 만든다.
- 모든 상태(위 표)를 만든다.
- 글자 대비 4.5:1, 아이콘·막대 3:1, 터치 48dp, 모든 아이콘 버튼에 설명(contentDescription).
- 실제 기기(Fold 8 커버 화면, Fold 8 펼친 화면)에서 렌더한 화면을 보고 끝낸다.

Don't (no-ui-slop 기준 + 이 앱의 결정)
- 일반 화면의 장식용 그라데이션·글래스모피즘·블러·빛번짐 금지. Phase 2-D3의 미디어 기반 플레이어 배경만 예외. 가사 글자에는 블러·glow를 적용하지 않는다.
- 똑같은 아이콘-제목-문장 카드 격자 금지.
- 이모지를 아이콘으로 쓰지 않는다.
- 가짜 숫자·가짜 기능·없는 데이터를 화면에 넣지 않는다.
- 한 화면에 서로 다른 스타일을 섞지 않는다 (예: 한 곳만 둥근 28dp 카드).
- Material 3 Expressive 의 겉모습 금지: MaterialShapes, ButtonGroup 폭 변형, SegmentedListItem 묶음 카드, LargeFlexibleTopAppBar, Emphasized 글꼴, expressive 스프링, LoadingIndicator(모양 바뀌는 로딩).
- 배경화면 색(dynamic color)으로 앱 색을 정하지 않는다.
- 색 있는 강조색을 쓰지 않는다. 강조는 모노.
- 그림자로 층을 나누지 않는다.
- 전체 화면 스피너 금지 (작은 영역은 작은 진행 표시).
- "확인", "제출" 같은 막연한 라벨 금지. 동사로 무엇을 하는지 쓴다.
- 다른 앱의 로고·브랜드 색(Spotify 초록, YouTube 빨강)·문구를 복사하지 않는다. 레퍼런스는 패턴만 배운다.

## Agent Prompt Guide

UI 작업 전에 이 파일을 읽는다. 색·글자·간격·모서리·모션은 ui/theme 의 토큰에서만 가져오고, 숫자를 화면 코드에 직접 쓰지 않는다.
새 화면은 먼저 글로 구조(먼저 보이는 것, 주 행동, 다음 단계)와 상태 목록을 적고 시작한다.
Material 컴포넌트는 기능 때문에 써도 되지만 색·모양·모션은 토큰으로 덮는다.
끝내기 전에 Compact 폭과 Medium 폭에서 렌더해 보고, 상태(불러오는 중, 오류, 오프라인, 비어 있음)를 실제로 띄워 확인한다. 코드만 읽고 "확인했다"고 하지 않는다.

## Decisions (2026-11-23)

- 가사 블러: 뺀다. 먼 줄도 흐리게 하지 않고 밝기(ambient.lyricInactive)만 낮춘다.
- 강조색: 모노. 색 있는 강조색(이전 제안 #F2B84B 포함)을 쓰지 않는다. 강조 = accent(흰색) + 굵기.
- 테마: 다크만으로 시작한다. 라이트 토큰은 만들지 않는다.
- 미니 카드 진행: 카드 아래 끝 2dp 흰 선. fill.progress 토큰은 띠와 함께 없앴다.
- 가사: 발음은 낱말 아래 작게, 구간마다 가수 아바타, 낱말 싱크는 낱말 단위로 밝아짐.
- (v3) 아바타는 큰 가사 줄의 세로 가운데에, 양쪽에 레일 세로선. 가사 쪽 가로 ⋯ 버튼은 없애고 오른쪽 위 ⋮ 하나만: ⋮ 시트 → "가사" → 가사 설정 단계(Spotify처럼 시트 안에서 들어가기). AI 미확인 작은 표시는 가사 화면에 남긴다.
- (v3) 가사 정보 시트는 앱 디자인 시스템으로 새로 그린다(사이트 모양을 옮기지 않음).
- (v3) 보관함 그리드: 타일 크기는 전부 같게 모양만 다르게, 채널 원은 네모와 같은 폭, 제목 최대 2줄 + 종류/만든 사람 1줄, 글자는 모두 왼쪽 정렬.
- 가사 출처: 가사 맨 아래 짧은 한 줄(누르면 시트) + 곡 정보 화면의 크레딧, 둘 다 둔다. AI 미확인은 가사 화면에 작게 표시.
- 아티스트: YouTube Music 내용 + 사이트 정보 섹션. 섹션은 YouTube Music 이 주는 대로.
- 채널: 업로드한 동영상 + 재생목록.
- 모양: 아티스트 = 둥근 네모, 채널 = 원. YouTube 관례와 일부러 반대로 둔다.
- 보관함: 칩 재생목록/아티스트/앨범/채널/노래(좋아요), 목록·그리드 전환(접음 3칸, 펼침 5–6칸), 정렬 기본 최근 추가.
- 앱에서 가사 수정 없음, 사이트 링크만. 완전 차단과 AI 차단은 각각 따로 안내.
- (v4) 레일은 조금 더 진하게: 새 토큰 line.strong(#3F3F46).
- (v4) 가수 정보가 없는 곡은 레일과 양쪽 아바타 칸을 빼고 가사를 넓게.
- (v4) 가사 아바타 28dp 유지.
- (v4) ⋮ 시트의 "가사" 행은 맨 위, 플레이어에서 연 시트에만.
- (v4) 가사 정보 시트 아래 버튼은 "사이트에서 고치기" 하나(곡 정보 버튼은 ⋮ 시트에 있으니 뺌).
- (v4) 목업에서 경첩 세로선 뺌.
- (v8) 저장 위치 알림에 되돌리기(그 한 번만, 처음 + 포함, 버튼·곡 수 같이 맞춤). "만들고 추가" 뒤 되돌리기는 새 재생목록까지 지움. 새 재생목록 이름 칸은 빈 칸으로 시작, 버튼은 "만들고 추가". 좋아요 표시한 곡 썸네일은 지금 모양 유지(나중에 이미지 주소로 바꿀 수 있게, 서버 얘기 필요).
- (v7) 저장 위치: 넣기·빼기마다 알림, 새 재생목록은 이름 단계 → 만들고 지금 곡 추가 → 저장된 묶음 맨 위, 정렬 = 최근 추가·이름순·최근 재생, 다 빼도 시트는 열린 채, 재생 화면에만(⋮ 행 없음), 펼친 화면은 오른쪽 칸 자리(칸 기억값은 안 바꿈).
- (v6) 재생목록에 추가: 재생 화면 제목 옆 하트 → 동그라미 + 하나. 처음 누르면 좋아요 표시한 곡에 바로 저장 + 저장 위치 반 시트, 끌면 전체(찾기·정렬, 취소/완료 없음), 누를 때마다 바로 반영, 다시 열면 저장된 곳이 위에 묶임, 다 빼면 + 로 돌아감. 모노(흰 원 + 어두운 체크).
- (v6) 아티스트 배너는 상태 표시줄 뒤까지(엣지 투 엣지), 상태 표시줄 글자는 그 위. 뒤로 버튼은 그대로(어둠 막·원 없음). 채널 화면은 지금처럼 배너 없음.
- (v5) 아티스트 화면: 배너가 위 막대까지 채우고 큰 이름 쪽으로 마스크로 사라짐. 위 막대는 투명·제목 없음으로 시작해 큰 이름이 가려질 때 배경과 제목이 페이드로 나타남.
- (v5) 펼친 플레이어의 플레이어 | 가사·대기열 사이 구분선 없음.
- (v5) 사이트에 YouTube Music 채널 id 칸(artists.ytm_artist_id 입력)을 넣기로 함. 사이트·서버 작업은 이 목업 범위 밖.
- (v4) 펼친 화면의 가사·대기열 칸은 필수 아님. 닫혀 있으면 플레이어가 가운데. 마지막 상태(가사/대기열/없음)를 기억해 다시 연다.

## Phase 2-1 추가 결정 (2026-11-26)

- 노래/동영상 전환은 기존 상단 위치와 기능을 유지하고 YouTube Music 참고 이미지의 형태로 변경한다. 활성 여부는 실제 반대 유형 콘텐츠의 존재로 결정한다. 참고 이미지의 캐스트/별 아이콘은 이번 요청 범위가 아니다.
- 스위치 아이콘은 앱의 Lucide 0.544.0 공식 `headphones` 및 `square-play` 원본을 사용한다. 사용자 요청으로 두 아이콘의 표시 크기만 기본 24dp의 90%(21.6dp)로 줄이며 48dp 터치 영역 및 다른 아이콘 크기는 유지한다.
- 접힌 대기열 및 펼친 대기열 칸의 제목은 "재생 중인 곳"과 실제 출처 이름이다. 실제 원래 페이지 ID가 있을 때만 이동하며 구 저장본은 추정하지 않는다. 보관함 노래는 기존 보관함 경로로 이동한다. 출처 정보가 없으면 이를 명시한다.
- 자동 믹스 이후에도 최초 재생 출처를 유지한다. 일반 다음 곡과 자동 추천 곡의 구분 및 페이지 이어붙이기/셔플/복원에서의 출처 보존은 Phase 2-5에서 검토한다. 추천 알고리즘을 임의로 개인 맞춤이라고 표시하지 않는다.
- 긴 곡 제목은 기존 marquee 방식 유지(말줄임 전환은 하지 않음). 시작 위치에서 정지 후 부드럽게 출발하고 감속하도록 한다. 구현 초기값은 정지 1500ms, 평균 이동 30dp/s, 시작·끝에서 최대 Motion.medium(300ms) 가감속. 앨범/아티스트 이동은 유지.
- 일시정지 아트 배율은 기존 0.90 유지. 저장 위치 시트 Phase 4, 가사 전면 개편 Phase 3, Tabler 별도 작업.

## Phase 2-5 결정 및 공통 컴포넌트 (2026-12-04)

- 다음 곡 추가: 이미 다음 곡에 존재하는 곡은 첫 시도를 막고 스낵바로 안내한다. 같은 추가 동작을 다시 선택하면 의도한 중복으로 독립 항목 ID를 부여해 추가한다. 다른 추가/대기열 편집 시 확인 상태를 초기화한다. 현재 곡만 있고 다음 곡에 없는 경우 바로 추가한다.
- 다음에 재생은 현재 곡 바로 뒤, 대기열 끝에 추가는 자동 추천 앞의 일반 다음 곡 끝. 수동 추가는 다음 곡으로 분류한다. 실제 추천 경계를 모르는 무한 믹스는 추정해서 나누지 않는다.
- 일반 다음 곡과 자동 추천 모두 왼쪽 스와이프 삭제 및 손잡이 재정렬을 허용한다. 현재 곡은 편집하지 않는다. 아직 합의되지 않은 추천/일반 경계 횡단은 막는다. 삭제는 로컬 대기열 항목만 변경하며 한 번의 유효한 되돌리기를 지원한다. 원본 서비스 재생목록을 변경하지 않는다.
- 접힘/펼침에서 공통 AppSheetSurface: 시트 내부 24dp, 펼침 440dp/하단 24dp, Radius.xl, 그립 32x4dp, 최대 높이 86%, 네이티브 드래그/스크롤/뒤로, 닫힌 다음 동작 실행. 계정·아티스트·플레이어 메뉴 공통.
- 목록 행은 Size.rowArt(48dp)/Size.row(64dp), 메뉴 행 최소 Size.touch(48dp). pageMargin은 16/24dp, 시트는 별도 24dp. 선택된 설정 카드는 바깥 여백과 별도로 Space.m 내부 좌우 여백. 이미 여백이 적용된 선반이나 화면에는 중복 적용하지 않는다.
- 대기열 스낵바는 앱 공통 색/동작을 사용하고 전체 플레이어에서는 현재 콘텐츠 칸 하단에 표시하여 재생 조작을 가리지 않는다.

## 2026-12-04 · 공통 행/버튼 일관성 보완

- 일반 목록: 터치/선택/눌림 배경은 행 전체 폭, 내부 콘텐츠에 화면 여백 16/24dp를 한 번 적용. 이미 부모가 여백을 제공하는 가로 선반은 예외. 좁은 분류 카드만 바깥 여백 + 12dp 내부 여백 사용.
- 시트: 모든 일반 메뉴·스위치·선택 행은 AppRowSurface를 공유. Figma Target/Sheet action row (33:1382) 48dp, Target/Account action (48:1651) 56dp/왼쪽 아이콘은 의도된 변형. 양쪽 모두 24dp 내부 여백, body 15sp regular, 22dp 메뉴 아이콘, 행 전체 눌림 배경. 선택 체크는 20dp. 로그아웃은 확인 대화상자이므로 이동 chevron을 붙이지 않는다. 기존 핸들만 표시하는 계정 정책은 유지.
- 눌림 상태: 원본 .row/.menuitem의 bg.raised, 100ms linear를 사용. 선택된 행의 추가 피드백은 bg.overlay. 키보드 포커스와 비활성 상태도 공통 처리. 텍스트 버튼과 아이콘 버튼은 48dp 터치 영역 및 가운데 정렬, 팝업 메뉴의 행도 공통 행 표면과 body 글자 사용. 곡 목록의 더보기는 플레이어와 동일한 AppActionSheet 및 AppSheetTrackHeader를 사용하며 닫힌 뒤 동작을 실행한다. 타일 고정 팝업은 공통 행을 쓰되 팝업 역할을 유지한다.
- 주/보조/텍스트/아이콘 버튼은 공통 눌림 및 비활성 피드백. 아웃라인은 line.strong 1dp, body 15sp. 아티스트 주 재생 버튼은 Figma의 56dp 원과 26dp 채운 아이콘, 전체 플레이어는 기존 72dp 재생 버튼을 유지한다. 미니 플레이어는 공통 48dp 아이콘 버튼을 사용한다. 선반 제목과 끝 동작은 동일한 페이지 여백에 맞춘다.
- 설정 행: Figma Target/Settings toggle row (42:1013) 기준 title.s/body.s, 설명 간격 4dp, 세로 12dp, 콘텐츠 간격 16dp, 실제 Switch 접근성 상태. 모든 스위치는 같은 40×24dp 트랙/18dp 썸. 가로 공간이 부족한 선택 칩은 다음 줄로 흐른다.
- 회귀 검증: 실제 계정 메뉴의 행 폭/높이/글꼴/바깥 여백 내 터치, 플레이어 메뉴와 공통 스위치/선택, 다음 곡 행의 아트 정렬. 기존 재생 엔진·가사 데이터·서버 정책은 변경하지 않는다.

## 2026-12-04 · 곡 목록 시트 수명 및 실제 터치 검증

- 곡 목록의 공통 액션 시트는 개별 LazyColumn 행이 아닌 Navigation 페이지의 CatalogSongMenuHost가 소유한다. 행 재사용·리프레시 및 접힘/펼침 시 소스 행의 수명에 의존하지 않는다. 곡과 앨범 링크 숨김 정책은 열 때 선택한 항목으로 유지하고 페이지/계정이 바뀌면 기존 호스트를 폐기한다. 별도 미리보기는 로컬 시트 사용.
- 앨범의 정확한 곡을 스크롤해 노출한 뒤 실제 옵션 터치/길게 누르기, 시트 폭 및 높이, 닫힘 후 실제 다음 곡 추가와 현재 곡 유지까지 접힘/펼침에서 검증한다. 기존 테스트 조건은 삭제하지 않는다.

## 2026-12-04 · Figma 메뉴 개정 및 2-5 리뷰

- Figma Player / Target · More / song (33:1406), video (33:1472), menu direct (33:1382), navigation (141:4846): 기능 아이콘은 왼쪽 22dp, 아이콘-라벨 간격 16dp, 이동/하위 화면에만 오른쪽 24dp chevron. 메뉴 행은 48dp, 계정 변형은 기존 56dp. 곡 헤더는 64dp/아트 48dp, 공통 그립은 위 8dp + 24dp 중심 정렬. 기존 전체 행 터치/모션 및 24dp 내부 여백 유지.
- 영상 재생 시 화질을 최상단에 배치하고 가사가 다음. ListStart/ListEnd/UsersRound/SquareBookmark/Share는 Figma가 명시한 Lucide 원본 Git blob으로 공통 AppIcons에 구현. 실제 곡/앨범/아티스트가 없으면 링크를 표시하지 않으며, 미구현 곡 정보(Phase 5)는 노출하지 않는다. 목록 메뉴에는 플레이어 전용 가사/화질을 추가하지 않는다.
- 중복 추가 재확인은 재생 항목 이동(수동/자동), 반복 변경, 실패한 추가 및 기존 편집 시 초기화한다. 경고가 서로 다른 재생 상태에 넘어가지 않도록 한다.
- 남은 QA: 긴 대기열 드래그의 가장자리 스크롤, 추천/일반 경계 이동 정책, 같은 곡을 반복 삽입한 실제 Media3의 gapless 전환, 새로 추가한 카탈로그 영상의 메타데이터 확인. 실기기에서는 Fold8 접힘·펼침의 메뉴/스와이프/드래그 및 전체 가사/재생 회귀를 확인한다.

## Phase 2-5 final review follow-up

- 대기열 수동 추가는 현재 큐의 검증된 항목 또는 읽기 전용 서비스 next 응답에서 정확한 요청 ID를 확인하고 복제한다. 다른 추천 목록을 활성 대기열에 설치하지 않으며, 확인 실패는 가짜 SONG 항목으로 대체하지 않는다. 진행 중 요청은 대기열 교체/곡 변경 시 폐기한다. 실제 영상/노래 쌍과 구간 매핑을 보존한다.
- 대기열 끝에 추가는 현재 불러온 일반 다음 곡의 마지막(자동 추천 직전)으로 정의한다. 뒤늦게 읽은 원본 페이지는 일반 구획을 확장하되 이미 수동 배치한 곡의 순서를 뒤집지 않는다. 전체 페이지 강제 조회는 하지 않는다. 이 해석은 사용자의 기존 '다음 곡에 포함' 조건을 우선한 구현 결정이다.
- 긴 목록의 손잡이 드래그는 viewport에서 포인터를 소유하고 화면 경계에서 자동 스크롤한다. 드래그 중 원래 행이 가려져도 시각적 복사본과 대상 ID 유지. 취소/곡 변경 시 커밋하지 않음. 현재·재생 완료 항목 및 원본/추천 경계는 보호한다.
- 아티스트 QA는 정확한 탭/분류/항목 태그로 이동한 뒤 아티스트 페이지 ID와 실제 재생 버튼을 검증하고 캡처한다. 이전 잘못된 캡처는 검증 근거로 사용하지 않는다.

## Open questions


- 기존 2026-11-23 단색 아트 틴트 배경 결정은 2026-12-06 Phase 2-D3 앰비언트 조명 결정으로 대체. 내부 표면 틴트 규칙은 유지.
- 비활성 가사 투명도: 지금 코드는 0.4 (대비 약 3.6:1). 0.55 로 올리자고 제안.
- 아트 모서리: 지금 28dp(전체)/8dp(헤더, 행). 12dp/4dp 로 통일 제안.

## v9 결정 (2026-11-23)
- 싱크 가사 줄 간격 1.5배 (사용자 결정 "간격 1.5배"): `.lline` 위아래 padding 8px → 12px, 줄 사이 간격 16dp → 24dp. 접은 화면·펼친 화면 공통.
- 간주(⋯) 줄 위아래 padding 18px → 22px (줄과 같이 +4px씩, 높이 46 → 54dp).
- 아바타는 계속 줄 중앙에 맞추고, 듀엣 스택이 다음 묶음과 겹치지 않는 것도 다시 확인함.

## 앱 결정 (2026-11-23)
- `lyrics_blocked`: Candy의 차단은 Candy 가사에만 적용한다. 그 곡의 YouTube Music 가사와 LRCLIB 가사는 보여도 된다. 서버가 404 `code: lyrics_blocked`로 답하면 기기에 저장된 Candy 응답은 지우고, 그 캐시로 Candy 가사를 다시 보여 주지 않는다.
- 플레이어 배경은 Phase 2-D3 AmbientBackdrop. 내부 표면은 기존 `art.surface` 규칙을 유지한다. 실험실(타임라인 플레이어, 세로 재생 중 글자, 접은 화면 옆 배치, 플레이어 바텀 시트, 대담한 아트 팔레트)과 Material 3 Expressive 겉모습은 쓰지 않는다.
- 선택된 탭은 밝기만 다르다. 선택 = text.primary, 나머지 = text.secondary. 알약, 밑줄, 그 밖의 선택 표시는 없다.
- 다이얼로그 모서리는 Radius.xl(16dp).
- 아이콘은 Lucide다. 전체 플레이어의 이전·다음은 Lucide의 닫힌 도형을 채운다. 미니 카드의 다음은 같은 채운 글리프다. 미니 카드에는 이전이 없다(2026-11-23).
- 72dp 재생 버튼의 일시정지는 채운 막대다. 미니 카드의 일시정지도 같은 채운 막대다. 그 밖의 일시정지는 선으로 둔다(2026-11-23).
- 미니 카드의 재생은 채운 삼각형이다(2026-11-23).
- 가사 아이콘: Lucide에 가사 글리프가 없다. 여는 따옴표 두 개와 그 아래 한 줄(후보 3)을 쓴다. 이 그림은 Lucide 글리프가 아니다(2026-11-23).
- 넓은 틀은 창 폭 500dp 이상이다. 커버 화면 가로는 따로 나누지 않는다.

## 설정·계정

- 프로필은 바텀 시트. 머리에는 핸들만 보이고 이메일은 없다. 행: 채널 링크가 있을 때만 내 채널, 설정, 로그아웃. 로그아웃은 기존 확인 대화상자.
- 설정은 분류 목록이다. 재생, 가사, 화면, 저장공간·캐시, 앱 정보·라이선스, 개발 플래그. 각 행은 아이콘, 제목, 한 줄 요약.
- 설정에 찾기가 있다. 맞는 글자는 굵게, 경로는 '가사 › 번역과 발음'처럼 보여 준다.
- 설정 첫 화면 아래에 테두리 알약 로그아웃. 로그인한 때만.
- 개발 플래그는 릴리스 빌드에서도 보인다.
- 폭 500dp 이상이면 목록과 내용이 나란하다. 고른 분류는 bg.raised 채움이다.

## Phase 2-D3 — ambient lighting (2026-12-06)

User-approved: hybrid edge/space lighting, clearly perceptible color, slowly moving album lighting; video follows actual displayed frames. This exception applies only inside the full player. The user additionally approved the measured Fold8 solo and pane layout revision below; menu, mini player, and feature milestones remain unchanged.

- User rejected the radial dots on real Fold8 video. All four-region/eight-point lights are removed. :designsystem owns AmbientTexture, AmbientMetrics, AmbientShader, AmbientReference and AmbientBackdrop. The app owns image/frame acquisition and media identity.
- Port the MIT @kawarp/core renderer (better-lyrics/kawarp at f4a4b29464d2d045d73748fe3c94aa7e311bc09d): 128×128 spatial texture, dark-area tint, eight Kawase blur passes with half-texel offsets, original two-octave simplex domain warp (intensity 1), saturation 1.5, vignette, dithering .008, cosine 1000ms album crossfade. Use existing bg.base as tint rather than an independent fixed purple; album opacity .75, video 1. Native AGSL for hardware canvas API 33+; equivalent texture-based low-res software fallback. Playback/lifecycle controls the time clock; no extra decoder or browser.
- Video: same displayed TextureView, at most one 128×72 capture per 83ms while playing, idle 250ms, skip unchanged timestamps. Prepare textures off the UI thread. Full-room warp follows the frame; a separate four-pass blurred frame is projected continuously from the actual media rect with clamped edge UVs and smooth distance/area falloff. No point or quadrant lights. Blend actual visible mixtures on interrupted frame transitions. The strong projection is restricted to the media-only safe area.
- New entry/track/variant invalidates video state; missing art falls back to bg.base. Disabled display.artColor uses neutral base. Reduced motion freezes the first available video frame and disables warp motion/crossfades. Preserve the setting and defaults.
- Bound the room to relative luminance .038; stronger media-only projection ceiling .23. Low-emphasis controls use shared white-alpha tokens rather than solid gray. Values and frame limits are initial implementation decisions; Fold8 GPU/frame timing, actual video and visual approval remain required. The browser extension's network-based animated-art discovery and audio beat detection are not ported; no changes to playback pipeline or permissions.
- QA: cover/inner and compact lyrics/queue; actual first frame, seek, pause, resume, transition, quality and fold; reduced motion, background lifecycle, disabled and failure; compare battery/thermal/frame drop behavior and text legibility. Fixture screenshots and mock samples are not live video evidence. No merge until new design and CI/QA review.

### Fold8 measured revision and strong video lighting

- Source: Figma Fold8 measured board 37:1534; updated inner solo 177:15401, lyrics 37:2035, queue 37:2109 (user approved 2026-12-06).
- Cover remains vertical. Inner solo: large media left, metadata, seek, transport and actions right, centered vertically. Inner lyrics/queue: actual panel left; player with smaller centered media and transport right; top bar moves into right pane, left tabs stay over panel. Narrow wide windows retain full-width transport fallback when a pane cannot fit the full touch targets. Current available actions remain functional; sleep timer/save action stay in their agreed phases.
- The same composed art, title, seek, transport and top bar occupy stable slots. Numeric rectangle interpolation uses existing Motion.mediumMs (300ms), Motion.easing (0.2,0,0,1); no new motion token and no detached Lookahead coordinates. Reduced motion snaps. Layout coordinates are measured inside safe drawing, not inferred from physical screen pixels. Real activity recreation/physical folding must still be verified.
- Add AppColors.bgRaisedTranslucent = bgRaised.copy(alpha=.60f), for player selection and raised content on ambient; preserve solid bgRaised for opaque surfaces and swipe gestures. Interpret 60% as Figma opacity, not 60% transparency.
- Continuous projection of the blurred actual video texture replaces perimeter point lights inside the media-only region. Text/lyrics/controls retain broad contrast-limited background. No extra decode/surface. Initial halo strength and thermal/actual frame behavior remain device QA.


### Phase 2-D3 tuning and audio-reactive revision (2026-12-06)

Supersedes the earlier clamped-edge/rectangular-mask halo. The actual sampled frame is
placed in a transparent padded RGBA texture, then convolved in premultiplied space
using three separable box filters approximating a Gaussian. Sigma is defined as a
percentage of the displayed video's shorter side. Zero padding produces natural
tails; the measured safe area changes the luminance ceiling, never the opacity
boundary. Video shader and external diffusion are independently enabled. No duplicate
video decoding, WebView, recording permission or output audio processing.

Settings > Ambient · Shader: shared AmbientOption/AmbientTuning registry (39 controls
plus the legacy master display.artColor switch); independent album/video opacity,
Kawase passes (0–40), warp, speed, saturation, dither, scale, tint, brightness,
crossfade/color response; separate halo opacity, Gaussian sigma, scale, brightness;
per-mode audio response, threshold, speed/zoom multipliers, attack/release; aspect-ratio
preserving video sample long edge, sample and render FPS. Values are persisted on
device and used by the native and software paths. Preview explicitly uses synthetic
image data, not live music. AppValueSlider is the shared native accessible settings
control. Existing Candy color, type, spacing, button and chip tokens remain.

JSON export uses Android CreateDocument(application/json), a user-selected destination,
and a snapshot captured when export begins. The versioned candy.ambient.settings v1
object contains enabled, album, video, halo, audio and performance only; no track,
device, account, cookie, raw audio, URL or credential. Unknown/bad local values fall
back or are bounded. There is no public import flow yet.

Audio analysis behavior is inspired by Better Lyrics Shaders' audioGraph.ts,
bassOnset.ts and videoSettings.ts at 37e47773f529a40cc3cecf5dfec23563ebdb79c8:
40–150Hz spectral energy, amplitude threshold, adaptive bass onset, visual
speed/zoom. That extension is GPL-3.0; this is an independently written DSP
implementation of the publicly described method, not a source-code translation or
license change. The earlier MIT Kawarp shader attribution remains. A read-only
ForwardingAudioSink wraps Media3's unchanged default sink, observes each PCM buffer
once, copies bounded samples to a bounded worker, aligns results with the sink's
playback timestamp and clears generations on media changes/seeks/flush. Encoded
output is left unchanged and unsupported PCM is neutral. Detection does not estimate
BPM; no management-site/Server change. Reduced motion, disabled/hidden full player,
and paused playback have no live response. Real Fold8 audio/visual timing, power,
thermal and on-device gapless PCM comparison remain gates, even after CI passes.


### D3 brightness control correction (2026-12-06)

The previous roomLuminance=.038 and videoHaloLuminance=.23 were unconditional
limits; a 100% opacity/brightness setting therefore could not display a bright
texture. These ceilings are now used ONLY by opt-in text protection. Album and
video each expose maxLuminancePercent (1–100, default 100 = unrestricted),
vignettePercent (0–100, default 0 = none, 15 = previous Kawarp corner falloff),
and protectText (default false). Halo exposes its independent maxLuminancePercent
(default 100). With protection off it does not inherit the room cap. With
protection on, the halo cap is at most 23% near media and the lower room/halo
limit outside. Relative luminance ceilings are NOT opacity. Cap the source
before mixing with bg.base, so opacity 0 returns base without halo, and opacity
100 uses the full processed texture when ceiling/brightness are 100. Natural
blur alpha, source colors, saturation, tint and other selected effects remain.
No added foreground scrim or automatic theme changes. With protection off,
bright art can reduce existing white-alpha foreground contrast. Enable protection
if needed. All seven settings are persisted/exported in the same v1 JSON groups
(46 detailed options plus master); missing keys in older presets use new defaults
without discarding existing values. Draw-time uniforms only, not texture rebuilds.
Native and software paths share effective limits. No playback, BPM, server or site changes.


## Phase 2-6 — sleep timer (2026-12-10, initial implementation for review)

- Reference: BitChord SleepTimer.kt and PlaybackService.kt at 06b658585891248bb7dafa117000b22540a96673. Behavior independently implemented against Candy PlayerModel/Media3, no GPL code import. Use native shared AppActionSheet, AppSheetHeading, AppChip, AppValueSlider, AppSheetSwitchRow, AppButton, AppIconButton and existing mono/alpha tokens. Timer icon is Lucide timer.svg (0.544.0). No Figma edits.
- Initial policy choices pending user review: presets 15/30/45/60 min; custom 5–720 minutes in 5-minute steps; explicit start/change/cancel. Optional final 30-second linear fade for timed mode, default OFF, save preference only. Time-based timer counts elapsedRealtime even if manually paused; current-track mode uses Media3 pauseAtEndOfMediaItems before auto-advance, including repeat-one, and cancels on manual change of entry/new queue. Seeking/variant switch does not cancel. Resume from a completed track boundary restarts that track. Timed timer survives skips, UI closure and background while process is alive; sign-out/reset and process recreation clear active request. No exact alarm permission or persistence of timers across process death.
- Only app/player volume is multiplied during fade; device volume unchanged, base volume restored after pause/cancel/replace. No change to ordinary gapless preparation, lyrics, network, server/site or ambient settings.
- Tests: monotonic deadlines, invalid/replaced/cancelled requests, fade and restoration, repeat-one/skip/reset, engine boundary event, cover/inner modal and shared active state. Actual Fold 8 service/lockscreen, PCM/gapless boundary, fade, thermal and UI verification remains in #51. Implementation and CI success are not physical-device approval.
