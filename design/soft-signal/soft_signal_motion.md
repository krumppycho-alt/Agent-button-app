# Soft Signal · Android 적용 가이드
풍선은 버튼 안의 작은 아이콘으로만 사용합니다. 세로·가로 위젯에서 상징과 이름의 짝을 유지하고, 크기가 모자라면 네 버튼을 억지로 줄이기보다 두 줄이나 세로 배치를 사용합니다. 터치 영역 최소 48dp. 라벨은 PNG에 넣지 말고 실제 TextView에 표시합니다.
- 켄: 파랑 + 십자 / 지: 분홍 + 겹원 / 피아: 보라 + 별 / 허브: 초록 + 격자. 색 없이도 이름·상징으로 구분합니다. 피아 추가는 시각 디자인이며, 라우팅은 기존 앱의 검증된 대상 설정을 사용합니다.
- 앱 내부 버튼 누름: 95 ms, 100% → 97%, Bézier (0.40, 0.00, 0.75, 0.35)
- 떼기·취소: 170 ms, 97% → 100%, Bézier (0.20, 0.75, 0.20, 1.00)
- 편집 패널 등장: 210 ms, 아래 8dp → 원래 위치, 투명 → 불투명. 같은 복귀 곡선.
- 반복 부유·바운스 없음. 작동은 지연하지 않습니다.

## 기존 View 버튼 (API 21+)
```xml
android:stateListAnimator="@animator/soft_signal_press_feedback"
```
기존 버튼이 elevation animator를 이미 쓰면 이 리소스로 덮지 말고 기존 selector에 scale 상태를 합칩니다. 시각 피드백만 바꾸며 클릭 핸들러, 링크, 권한, 전송 로직을 수정하지 않습니다.

## 패널 등장 (Kotlin, 기존 화면에서 1회 실행)
```kotlin
val animate = android.os.Build.VERSION.SDK_INT < 26 ||
    android.animation.ValueAnimator.areAnimatorsEnabled()
if (animate) {
    android.animation.AnimatorInflater
        .loadAnimator(panel.context, R.animator.soft_signal_panel_enter)
        .apply { setTarget(panel); start() }
} else {
    panel.alpha = 1f
    panel.translationY = 0f
}
```
패널을 표시할 때만 실행합니다. 재호출 가능성이 있으면 인스턴스를 저장하고 이전 인스턴스를 취소하세요. 홈 위젯을 그리는 RemoteViews에 이 Animator를 붙이지 않습니다. 위젯은 런처의 기본 눌림 상태를 우선 사용하고, 커스텀 가능한 호스트에서는 soft_signal_widget_press를 포그라운드 ripple로 검증한 후 적용합니다. 성공이나 발송 상태로 읽힐 만한 모션은 넣지 않습니다.

## 파일 및 확인
- android/res: 배치 가능한 리소스. 적응형 아이콘의 경우 기존 manifest 라우팅과 기존 레거시 아이콘을 건드리지 않고 적용 여부를 결정합니다.
- PNG는 sRGB. 표시용 샘플과 달리 실제 리소스에는 글자가 없습니다.
- launcher foreground 중요 형태 측은 공식 안전 중앙 66dp(432px 내 264px)를 만족합니다.
- 실기기 확인: 밝고 어두운 배경에서 가로 1~4개와 세로 보기, 누른 뒤 취소, TalkBack 라벨, 애니메이션 끄기. 메인 코드·APK·홈 런처 동작은 이 패키지에 포함되지 않습니다.
- Android 참고: https://developer.android.com/reference/android/view/animation/PathInterpolator · https://developer.android.com/develop/ui/views/appwidgets
