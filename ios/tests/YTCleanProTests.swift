import AVFoundation
import WebKit
import XCTest
@testable import YTCleanPro

final class YTCleanProTests: XCTestCase {

    func testContentRuleListJsonCompilesWithWebKit() {
        let expectation = expectation(description: "WKContentRuleListStore compiles rules")
        guard let raw = ContentBlockerLoader.loadRuleJsonString() else {
            XCTFail("Missing content_block_rules.json in bundle")
            return
        }
        WKContentRuleListStore.default().compileContentRuleList(
            forIdentifier: "yt_clean_ios_test_rules",
            encodedContentRuleList: raw
        ) { list, error in
            XCTAssertNil(error, "Content rule compile error: \(String(describing: error))")
            XCTAssertNotNil(list)
            expectation.fulfill()
        }
        wait(for: [expectation], timeout: 5.0)
    }

    func testAdBlockUrlHelperDetectsGoogleAuthAndVideoId() {
        XCTAssertTrue(AdBlockUrlHelper.isGoogleAuthUrl("https://accounts.google.com/ServiceLogin?service=youtube"))
        XCTAssertTrue(AdBlockUrlHelper.isGoogleAuthUrl("https://accounts.youtube.com/accounts/SetSID"))
        XCTAssertFalse(AdBlockUrlHelper.isGoogleAuthUrl("https://m.youtube.com/watch?v=dQw4w9WgXcQ"))
        XCTAssertTrue(AdBlockUrlHelper.isGoogleSignInEntryUrl("https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fm.youtube.com%2F"))
        XCTAssertTrue(AdBlockUrlHelper.isGoogleSignInEntryUrl("https://m.youtube.com/signin"))
        XCTAssertFalse(AdBlockUrlHelper.isGoogleSignInEntryUrl("https://m.youtube.com/watch?v=dQw4w9WgXcQ"))
        XCTAssertFalse(AdBlockUrlHelper.isReturnedYouTubeSessionUrl("https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fm.youtube.com%2F"))
        XCTAssertFalse(AdBlockUrlHelper.isReturnedYouTubeSessionUrl("https://accounts.youtube.com/accounts/SetSID"))
        XCTAssertTrue(AdBlockUrlHelper.isReturnedYouTubeSessionUrl("https://m.youtube.com/"))

        XCTAssertEqual(AdBlockUrlHelper.extractVideoId("https://m.youtube.com/watch?v=dQw4w9WgXcQ"), "dQw4w9WgXcQ")
        XCTAssertEqual(AdBlockUrlHelper.extractVideoId("https://youtu.be/dQw4w9WgXcQ?t=42"), "dQw4w9WgXcQ")
        XCTAssertEqual(AdBlockUrlHelper.extractVideoId("https://www.youtube.com/shorts/AbCdEf12345"), "AbCdEf12345")
    }

    func testAudioSessionInterruptionClassifierPausesCleanlyOnCalls() {
        XCTAssertEqual(
            AudioEnvironmentClassifier.handleInterruption(isBegan: true, shouldResumeOption: false),
            .pauseAndHold
        )
        XCTAssertEqual(
            AudioEnvironmentClassifier.handleInterruption(isBegan: true, shouldResumeOption: false, reasonRaw: 1, wasSuspended: false),
            .ignore
        )
        XCTAssertEqual(
            AudioEnvironmentClassifier.handleInterruption(isBegan: true, shouldResumeOption: false, reasonRaw: 0, wasSuspended: true),
            .ignore
        )
        XCTAssertEqual(
            AudioEnvironmentClassifier.handleInterruption(isBegan: false, shouldResumeOption: true),
            .clearAllowResume(true)
        )
        XCTAssertTrue(
            AudioEnvironmentClassifier.shouldPauseForRouteChange(
                reasonRaw: AVAudioSession.RouteChangeReason.oldDeviceUnavailable.rawValue
            )
        )
    }

    func testSponsorBlockAndLrcAndRydParsing() throws {
        XCTAssertEqual(SponsorBlockClient.sha256Prefix("dQw4w9WgXcQ", length: 4).count, 4)

        let sbJson = """
        [{"videoID":"dQw4w9WgXcQ","segments":[{"category":"sponsor","segment":[10.0,30.0]}]}]
        """.data(using: .utf8)!
        let segs = SponsorBlockClient.parseSegmentsForVideo(data: sbJson, videoId: "dQw4w9WgXcQ")
        XCTAssertEqual(segs.count, 1)
        XCTAssertEqual(segs[0].category, "sponsor")

        XCTAssertEqual(RydClient.formatCompact(12400), "12.4K")
        XCTAssertEqual(RydClient.formatCompact(1_500_000), "1.5M")

        let lrc = "[00:12.50]First line\n[00:25.00]Second line"
        let lines = LrcLyricsClient.parseLrc(lrc)
        XCTAssertEqual(lines.count, 2)
        XCTAssertEqual(LrcLyricsClient.activeLineIndex(in: lines, positionMs: 15_000), 0)
        XCTAssertEqual(LrcLyricsClient.activeLineIndex(in: lines, positionMs: 26_000), 1)
    }

    func testBookmarkAndQueueRoundTrip() {
        let q = [QueueItem(title: "Track 1", url: "https://m.youtube.com/watch?v=abc", channel: "CH")]
        let qBack = BookmarkAndQueueStore.parseQueue(BookmarkAndQueueStore.serializeQueue(q))
        XCTAssertEqual(qBack, q)

        let b = [VideoBookmark(title: "Mix", url: "https://m.youtube.com/watch?v=xyz", timestampSec: 90, createdAtMs: 1234)]
        let bBack = BookmarkAndQueueStore.parseBookmarks(BookmarkAndQueueStore.serializeBookmarks(b))
        XCTAssertEqual(bBack, b)
    }
}
