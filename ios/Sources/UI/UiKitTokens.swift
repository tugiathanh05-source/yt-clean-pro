import SwiftUI

enum YTTheme {
    static let bgAmoled = Color(red: 0x08 / 255.0, green: 0x08 / 255.0, blue: 0x0A / 255.0)
    static let bgSurface = Color(red: 0x0F / 255.0, green: 0x0F / 255.0, blue: 0x13 / 255.0)
    static let surfaceCard = Color(red: 0x18 / 255.0, green: 0x18 / 255.0, blue: 0x1F / 255.0)
    static let surfaceMuted = Color(red: 0x22 / 255.0, green: 0x22 / 255.0, blue: 0x2C / 255.0)
    static let border = Color(red: 0x26 / 255.0, green: 0x26 / 255.0, blue: 0x30 / 255.0)
    static let divider = Color(red: 0x1D / 255.0, green: 0x1D / 255.0, blue: 0x25 / 255.0)
    static let accentRed = Color(red: 0xFF / 255.0, green: 0x00 / 255.0, blue: 0x33 / 255.0)
    static let accentRedSoft = Color(red: 0xFF / 255.0, green: 0x4D / 255.0, blue: 0x6D / 255.0)
    static let accentGreen = Color(red: 0x16 / 255.0, green: 0xA3 / 255.0, blue: 0x4A / 255.0)
    static let textPrimary = Color(red: 0xF8 / 255.0, green: 0xFA / 255.0, blue: 0xFC / 255.0)
    static let textSecondary = Color(red: 0x94 / 255.0, green: 0xA3 / 255.0, blue: 0xB8 / 255.0)

    static func formatClock(_ ms: Int64) -> String {
        guard ms > 0 else { return "00:00" }
        let sec = ms / 1000
        return String(format: "%02d:%02d", sec / 60, sec % 60)
    }
}
