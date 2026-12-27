import CryptoKit
import Foundation

enum SponsorBlockClient {
    static func sha256Prefix(_ videoId: String, length: Int = 4) -> String {
        let digest = SHA256.hash(data: Data(videoId.utf8))
        let hex = digest.map { String(format: "%02x", $0) }.joined()
        return String(hex.prefix(max(4, min(8, length))))
    }

    static func parseSegmentsForVideo(data: Data, videoId: String) -> [SponsorSegment] {
        guard let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] else { return [] }
        var out: [SponsorSegment] = []
        for entry in arr {
            if let entryVid = entry["videoID"] as? String, entryVid != videoId { continue }
            guard let segments = entry["segments"] as? [[String: Any]] else { continue }
            for seg in segments {
                guard let category = seg["category"] as? String,
                      let pair = seg["segment"] as? [Double], pair.count >= 2,
                      pair[1] > pair[0] + 0.35 else { continue }
                out.append(SponsorSegment(category: category, start: pair[0], end: pair[1]))
            }
        }
        return out.sorted { $0.start < $1.start }
    }

    static func fetchSegments(videoId: String) async -> [SponsorSegment] {
        guard !videoId.isEmpty else { return [] }
        let prefix = sha256Prefix(videoId)
        let cats = "categories=[\"sponsor\",\"intro\",\"outro\",\"selfpromo\",\"interaction\",\"music_offtopic\",\"poi_highlight\"]"
        guard let encodedCats = cats.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed),
              let url = URL(string: "https://sponsor.ajay.app/api/skipSegments/\(prefix)?\(encodedCats)") else { return [] }
        do {
            let (data, resp) = try await URLSession.shared.data(from: url)
            guard (resp as? HTTPURLResponse)?.statusCode == 200 else { return [] }
            return parseSegmentsForVideo(data: data, videoId: videoId)
        } catch {
            return []
        }
    }
}

enum RydClient {
    static func parseDislikes(data: Data) -> Int? {
        guard let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let dislikes = obj["dislikes"] as? Int else { return nil }
        return dislikes
    }

    static func formatCompact(_ n: Int) -> String {
        if n >= 1_000_000 {
            return String(format: "%.1fM", Double(n) / 1_000_000.0).replacingOccurrences(of: ".0", with: "")
        }
        if n >= 1_000 {
            return String(format: "%.1fK", Double(n) / 1_000.0).replacingOccurrences(of: ".0", with: "")
        }
        return "\(n)"
    }

    static func fetchDislikeText(videoId: String) async -> String? {
        guard !videoId.isEmpty,
              let url = URL(string: "https://returnyoutubedislikeapi.com/votes?videoId=\(videoId)") else { return nil }
        do {
            let (data, resp) = try await URLSession.shared.data(from: url)
            guard (resp as? HTTPURLResponse)?.statusCode == 200,
                  let count = parseDislikes(data: data) else { return nil }
            return formatCompact(count)
        } catch {
            return nil
        }
    }
}

enum LrcLyricsClient {
    static func cleanTitleForQuery(_ title: String) -> String {
        var s = title
        let patterns = [
            "\\s*\\([^)]*(official|video|audio|mv|lyric|4k|hd|remaster)[^)]*\\)",
            "\\s*\\[[^\\]]*(official|video|audio|mv|lyric|4k|hd)[^\\]]*\\]",
            "\\s*\\|\\s*OFFICIAL.*$"
        ]
        for p in patterns {
            if let regex = try? NSRegularExpression(pattern: p, options: [.caseInsensitive]) {
                let range = NSRange(s.startIndex..<s.endIndex, in: s)
                s = regex.stringByReplacingMatches(in: s, range: range, withTemplate: "")
            }
        }
        return s.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    static func parseLrc(_ lrc: String) -> [LrcLine] {
        guard let regex = try? NSRegularExpression(pattern: "\\[(\\d{1,2}):(\\d{2})(?:\\.(\\d{1,3}))?\\](.*)") else {
            return []
        }
        var lines: [LrcLine] = []
        for raw in lrc.components(separatedBy: .newlines) {
            let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
            let range = NSRange(trimmed.startIndex..<trimmed.endIndex, in: trimmed)
            guard let m = regex.firstMatch(in: trimmed, range: range),
                  let minR = Range(m.range(at: 1), in: trimmed),
                  let secR = Range(m.range(at: 2), in: trimmed),
                  let txtR = Range(m.range(at: 4), in: trimmed) else { continue }
            let mins = Int64(trimmed[minR]) ?? 0
            let secs = Int64(trimmed[secR]) ?? 0
            var fracMs: Int64 = 0
            if m.range(at: 3).location != NSNotFound, let fR = Range(m.range(at: 3), in: trimmed) {
                let fStr = String(trimmed[fR])
                let fVal = Int64(fStr) ?? 0
                fracMs = fStr.count == 2 ? fVal * 10 : (fStr.count == 1 ? fVal * 100 : fVal)
            }
            let text = trimmed[txtR].trimmingCharacters(in: .whitespaces)
            guard !text.isEmpty else { continue }
            lines.append(LrcLine(timeMs: mins * 60_000 + secs * 1_000 + fracMs, text: text))
        }
        return lines.sorted { $0.timeMs < $1.timeMs }
    }

    static func activeLineIndex(in lines: [LrcLine], positionMs: Int64) -> Int {
        var idx = -1
        for (i, line) in lines.enumerated() {
            if line.timeMs <= positionMs {
                idx = i
            } else {
                break
            }
        }
        return idx
    }

    static func fetchLyrics(title: String, artist: String) async -> (lines: [LrcLine], plain: String?) {
        let cleaned = cleanTitleForQuery(title)
        guard !cleaned.isEmpty else { return ([], nil) }
        var comps = URLComponents(string: "https://lrclib.net/api/get")
        comps?.queryItems = [
            URLQueryItem(name: "track_name", value: cleaned),
            URLQueryItem(name: "artist_name", value: artist == "YouTube" ? "" : artist)
        ]
        guard let url = comps?.url else { return ([], nil) }
        do {
            let (data, resp) = try await URLSession.shared.data(from: url)
            guard (resp as? HTTPURLResponse)?.statusCode == 200,
                  let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
                return ([], nil)
            }
            let synced = obj["syncedLyrics"] as? String ?? ""
            let plain = obj["plainLyrics"] as? String
            return (parseLrc(synced), plain)
        } catch {
            return ([], nil)
        }
    }
}
