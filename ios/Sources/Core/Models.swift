import Foundation

enum AppTab: String, CaseIterable, Identifiable {
    case home = "Trang chủ"
    case music = "YT Music"
    case rider = "Xe máy"
    case library = "Thư viện"
    case settings = "Cài đặt"

    var id: String { rawValue }
}

enum EqPreset: Int, CaseIterable, Identifiable {
    case off = 0
    case windRider = 1
    case vocalPodcast = 2
    case bassBoost = 3
    case balanced = 4

    var id: Int { rawValue }

    var label: String {
        switch self {
        case .off: return "Mặc định (Tắt EQ)"
        case .windRider: return "Đi Xe Máy (Chống gió)"
        case .vocalPodcast: return "Podcast / Giọng nói"
        case .bassBoost: return "Bass Sâu (Nhạc Sàn)"
        case .balanced: return "Sáng & Trong (Hi-Fi)"
        }
    }

    var shortLabel: String {
        switch self {
        case .off: return "EQ Hi-Fi"
        case .windRider: return "EQ Gió"
        case .vocalPodcast: return "EQ Giọng"
        case .bassBoost: return "EQ Bass"
        case .balanced: return "EQ Sáng"
        }
    }
}

struct VideoBookmark: Codable, Identifiable, Equatable {
    var title: String
    var url: String
    var timestampSec: Int
    var createdAtMs: Int64

    var id: String { "\(url)#\(timestampSec)#\(createdAtMs)" }
}

struct QueueItem: Codable, Identifiable, Equatable {
    var title: String
    var url: String
    var channel: String

    var id: String { "\(url)#\(title)" }
}

struct RidePlaylist: Codable, Identifiable, Equatable {
    var name: String
    var url: String

    var id: String { "\(name)#\(url)" }
}

struct SponsorSegment: Codable, Equatable {
    var category: String
    var start: Double
    var end: Double
}

struct LrcLine: Identifiable, Equatable {
    let timeMs: Int64
    let text: String
    var id: String { "\(timeMs)#\(text)" }
}

enum BookmarkAndQueueStore {
    private static let encoder = JSONEncoder()
    private static let decoder = JSONDecoder()

    static func parseBookmarks(_ json: String) -> [VideoBookmark] {
        guard let data = json.data(using: .utf8), !json.isEmpty else { return [] }
        return (try? decoder.decode([VideoBookmark].self, from: data)) ?? []
    }

    static func serializeBookmarks(_ items: [VideoBookmark]) -> String {
        guard let data = try? encoder.encode(items), let str = String(data: data, encoding: .utf8) else { return "[]" }
        return str
    }

    static func parseQueue(_ json: String) -> [QueueItem] {
        guard let data = json.data(using: .utf8), !json.isEmpty else { return [] }
        return (try? decoder.decode([QueueItem].self, from: data)) ?? []
    }

    static func serializeQueue(_ items: [QueueItem]) -> String {
        guard let data = try? encoder.encode(items), let str = String(data: data, encoding: .utf8) else { return "[]" }
        return str
    }

    static func parseRidePlaylists(_ json: String) -> [RidePlaylist] {
        guard let data = json.data(using: .utf8), !json.isEmpty else { return [] }
        return (try? decoder.decode([RidePlaylist].self, from: data)) ?? []
    }

    static func serializeRidePlaylists(_ items: [RidePlaylist]) -> String {
        guard let data = try? encoder.encode(items), let str = String(data: data, encoding: .utf8) else { return "[]" }
        return str
    }
}

enum AdBlockUrlHelper {
    static func isGoogleAuthUrl(_ urlString: String?) -> Bool {
        guard let raw = urlString?.trimmingCharacters(in: .whitespacesAndNewlines), !raw.isEmpty,
              let url = URL(string: raw), let host = url.host?.lowercased() else {
            return false
        }
        let pathLower = url.path.lowercased()
        return host.hasPrefix("accounts.google.") ||
            host.contains(".accounts.google.") ||
            host == "accounts.youtube.com" ||
            host.hasPrefix("myaccount.google.") ||
            host.hasPrefix("gds.google.") ||
            host.hasPrefix("consent.google.") ||
            host == "consent.youtube.com" ||
            host == "gstatic.com" ||
            host.hasSuffix(".gstatic.com") ||
            host == "apis.google.com" ||
            host == "withgoogle.com" ||
            host.hasSuffix(".withgoogle.com") ||
            host == "recaptcha.net" ||
            host.hasSuffix(".recaptcha.net") ||
            ((host == "youtube.com" || host.hasSuffix(".youtube.com") || host.contains(".google.")) && (
                pathLower.contains("/servicelogin") ||
                pathLower.contains("/checkcookie") ||
                pathLower.contains("/setsid") ||
                pathLower.hasPrefix("/signin") ||
                pathLower.contains("/o/oauth")
            ))
    }

    static func isGoogleSignInEntryUrl(_ urlString: String?) -> Bool {
        guard let raw = urlString?.trimmingCharacters(in: .whitespacesAndNewlines), !raw.isEmpty,
              let url = URL(string: raw), let host = url.host?.lowercased() else {
            return false
        }
        let pathLower = url.path.lowercased()
        if host.hasPrefix("accounts.google.") || host.contains(".accounts.google.") || host == "accounts.youtube.com" {
            return !pathLower.contains("/logout")
        }
        if host == "youtube.com" || host.hasSuffix(".youtube.com") {
            return pathLower == "/signin" || pathLower.hasPrefix("/signin/") || pathLower.contains("/servicelogin")
        }
        return false
    }

    static func isReturnedYouTubeSessionUrl(_ urlString: String?) -> Bool {
        guard let raw = urlString?.trimmingCharacters(in: .whitespacesAndNewlines), !raw.isEmpty,
              let url = URL(string: raw), let host = url.host?.lowercased() else {
            return false
        }
        let pathLower = url.path.lowercased()
        let isYtContentHost = host == "m.youtube.com" || host == "www.youtube.com" || host == "music.youtube.com" || host == "youtube.com"
        guard isYtContentHost else { return false }
        return !pathLower.hasPrefix("/signin") && !pathLower.contains("/servicelogin") && !pathLower.contains("/logout") && !pathLower.contains("checkcookie")
    }

    static func isInternalGoogleOrYouTubeHost(_ host: String) -> Bool {
        let h = host.lowercased()
        return h == "youtube.com" ||
            h.hasSuffix(".youtube.com") ||
            h == "youtu.be" ||
            h == "google.com" ||
            h.hasSuffix(".google.com") ||
            h.contains(".google.") ||
            h == "gstatic.com" ||
            h.hasSuffix(".gstatic.com") ||
            h.hasSuffix(".googleapis.com") ||
            h.hasSuffix(".googleusercontent.com") ||
            h == "withgoogle.com" ||
            h.hasSuffix(".withgoogle.com") ||
            h == "recaptcha.net" ||
            h.hasSuffix(".recaptcha.net") ||
            h.hasSuffix(".ggpht.com")
    }

    static func extractVideoId(_ urlStr: String?) -> String {
        guard let s = urlStr, let u = URL(string: s), let host = u.host?.lowercased() else { return "" }
        if host == "youtu.be" {
            return u.path.trimmingCharacters(in: CharacterSet(charactersIn: "/")).components(separatedBy: "/").first ?? ""
        }
        if let comps = URLComponents(url: u, resolvingAgainstBaseURL: false),
           let v = comps.queryItems?.first(where: { $0.name == "v" })?.value, !v.isEmpty {
            return v
        }
        let parts = u.path.components(separatedBy: "/").filter { !$0.isEmpty }
        if parts.count >= 2, ["shorts", "embed", "live"].contains(parts[0]) {
            return parts[1]
        }
        return ""
    }
}
