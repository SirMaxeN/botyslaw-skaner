import CoreImage
import Foundation

/// Writes list crops before a frame can be skipped by the screen recognition queue.
final class InventoryFrameRecorder {
    private struct Track {
        let clip: InventoryClip
        let bounds: CGRect
        let writer: InventoryClipWriter
        var maxRenderMillis = 0
        var slowRenders = 0
        var failedRenders = 0
        var directFrames = 0
        var sampler = InventoryPixelSampler()
    }

    private let lock = NSLock()
    private lazy var imageContext = CIContext(options: [.cacheIntermediates: false])
    private let colorSpace = CGColorSpaceCreateDeviceGray()
    private var tracks: [String: Track] = [:]
    private var activeKey: String?
    private var latest: Data?

    func reset() {
        lock.lock()
        defer { lock.unlock() }
        tracks.removeAll()
        activeKey = nil
        latest = nil
    }

    func activate(session: UUID, key: String, clip: InventoryClip, region: CGRect) {
        lock.lock()
        defer { lock.unlock() }
        if activeKey == key { return }
        activeKey = nil
        latest = nil
        if tracks[key] == nil {
            do {
                let writer = try InventoryClipWriter(session: session, key: key, clip: clip)
                tracks[key] = Track(clip: clip, bounds: region, writer: writer)
            } catch {
                DiagnosticEvents.broadcast.record("scan.inventory_clip_open_failed", key)
                return
            }
        }
        activeKey = key
    }

    func pause() {
        lock.lock()
        defer { lock.unlock() }
        activeKey = nil
        latest = nil
    }

    func latestFrame() -> Data? {
        lock.lock()
        defer { lock.unlock() }
        return latest
    }

    func record(_ pixels: CVPixelBuffer, orientation: Int32, millis: Int64) {
        lock.lock()
        defer { lock.unlock() }
        guard let key = activeKey, var track = tracks[key] else { return }
        let began = ProcessInfo.processInfo.systemUptime
        let direct = track.sampler.crop(pixels, orientation: orientation, region: track.bounds,
                                        width: track.clip.width, height: track.clip.height)
        guard let grayscale = direct ?? render(pixels, orientation: orientation, track: track) else {
            track.failedRenders += 1
            tracks[key] = track
            return
        }
        if direct != nil { track.directFrames += 1 }
        track.writer.append(grayscale, millis: millis)
        latest = grayscale
        let elapsed = Int((ProcessInfo.processInfo.systemUptime - began) * 1000)
        track.maxRenderMillis = max(track.maxRenderMillis, elapsed)
        if elapsed >= 16 { track.slowRenders += 1 }
        tracks[key] = track
    }

    func finish() -> [String: InventoryClip] {
        lock.lock()
        defer { lock.unlock() }
        var complete: [String: InventoryClip] = [:]
        for (key, track) in tracks {
            track.writer.close()
            DiagnosticEvents.broadcast.record("scan.inventory_clip_saved",
                "\(key):frames=\(track.writer.frames),largestGap=\(track.writer.largestGap)," +
                "renderMaxMs=\(track.maxRenderMillis),slowRenders=\(track.slowRenders),failedRenders=\(track.failedRenders),directFrames=\(track.directFrames)")
            if track.writer.frames > 0 {
                var clip = track.clip
                clip.incomplete = track.writer.incomplete
                complete[key] = clip
            }
        }
        tracks.removeAll()
        activeKey = nil
        latest = nil
        return complete
    }

    private func render(_ pixels: CVPixelBuffer, orientation: Int32, track: Track) -> Data? {
        let image = CIImage(cvPixelBuffer: pixels).oriented(forExifOrientation: orientation)
        let extent = image.extent
        guard extent.width > 0, extent.height >= extent.width else { return nil }
        let box = track.bounds
        let original = CGRect(x: extent.minX + box.minX * extent.width,
                              y: extent.minY + box.minY * extent.height,
                              width: box.width * extent.width, height: box.height * extent.height)
        let width = track.clip.width
        let height = track.clip.height
        let bounds = CGRect(x: 0, y: 0, width: CGFloat(width), height: CGFloat(height))
        let crop = image.cropped(to: original)
            .transformed(by: CGAffineTransform(translationX: -original.minX, y: -original.minY))
            .transformed(by: CGAffineTransform(scaleX: bounds.width / original.width,
                                               y: bounds.height / original.height))
        guard let bitmap = imageContext.createCGImage(crop, from: bounds) else { return nil }
        var grayscale = Data(count: width * height)
        let rendered = grayscale.withUnsafeMutableBytes { buffer -> Bool in
            guard let context = CGContext(data: buffer.baseAddress, width: width, height: height, bitsPerComponent: 8,
                                          bytesPerRow: width, space: colorSpace,
                                          bitmapInfo: CGImageAlphaInfo.none.rawValue) else { return false }
            context.draw(bitmap, in: bounds)
            return true
        }
        return rendered ? grayscale : nil
    }
}
