import SwiftUI

struct FloatingBubbleView: View {
    @ObservedObject var prefs: AppPrefs
    let adCount: Int
    let isOpen: Bool
    let containerSize: CGSize
    let onTap: () -> Void

    @GestureState private var dragOffset: CGSize = .zero

    private var compactBadge: String {
        if adCount >= 1_000_000 {
            return String(format: "%.1fM", Double(adCount) / 1_000_000.0).replacingOccurrences(of: ".0", with: "")
        }
        if adCount >= 10_000 { return "\(adCount / 1000)k" }
        return "\(adCount)"
    }

    var body: some View {
        let margin: CGFloat = 14
        let orbSize: CGFloat = 54
        let minY: CGFloat = 74
        let maxY = max(minY + 40, containerSize.height - 96)
        let baseX = prefs.bubbleEdgeRight ? (containerSize.width - orbSize / 2 - margin) : (orbSize / 2 + margin)
        let baseY = min(maxY, max(minY, containerSize.height * prefs.bubbleYFraction))

        ZStack(alignment: .topTrailing) {
            Circle()
                .fill(
                    LinearGradient(
                        colors: isOpen
                            ? [Color(red: 0.16, green: 0.16, blue: 0.21), Color(red: 0.08, green: 0.08, blue: 0.10)]
                            : [Color(red: 1.0, green: 0.16, blue: 0.33), Color(red: 0.72, green: 0.0, blue: 0.15), YTTheme.surfaceCard],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    )
                )
                .frame(width: orbSize, height: orbSize)
                .overlay(
                    Circle().stroke(isOpen ? YTTheme.accentRedSoft : Color.white.opacity(0.38), lineWidth: 2)
                )
                .shadow(color: YTTheme.accentRed.opacity(isOpen ? 0.25 : 0.45), radius: 12, x: 0, y: 4)
                .overlay(
                    Image(systemName: isOpen ? "xmark" : "play.fill")
                        .font(.system(size: isOpen ? 18 : 20, weight: .bold))
                        .foregroundColor(.white)
                )

            Text(compactBadge)
                .font(.system(size: 10, weight: .bold))
                .foregroundColor(.white)
                .padding(.horizontal, 6)
                .padding(.vertical, 2)
                .background(YTTheme.accentGreen)
                .clipShape(Capsule())
                .overlay(Capsule().stroke(YTTheme.bgAmoled, lineWidth: 2))
                .offset(x: 6, y: -5)
        }
        .position(x: baseX + dragOffset.width, y: min(maxY, max(minY, baseY + dragOffset.height)))
        .onTapGesture {
            onTap()
        }
        .gesture(
            DragGesture()
                .updating($dragOffset) { value, state, _ in
                    state = value.translation
                }
                .onEnded { value in
                    let finalX = baseX + value.translation.width
                    let finalY = min(maxY, max(minY, baseY + value.translation.height))
                    withAnimation(.spring(response: 0.28, dampingFraction: 0.78)) {
                        prefs.bubbleEdgeRight = finalX >= containerSize.width / 2
                        prefs.bubbleYFraction = Double(finalY / max(1, containerSize.height))
                    }
                }
        )
    }
}
