import Foundation

/// Measures ReplayKit delivery separately from frames skipped while analysis is busy.
final class BroadcastVideoCadence {
    private struct Metrics {
        var received = 0
        var droppedWhileBusy = 0
        var lastTimestamp: Double?
        var maxGap: Double = 0
        var gapsOver100ms = 0
    }

    private let lock = NSLock()
    private var key: String?
    private var metrics: [String: Metrics] = [:]

    func begin() {
        lock.lock()
        defer { lock.unlock() }
        key = nil
        metrics.removeAll()
    }

    func track(key: String?) {
        lock.lock()
        defer { lock.unlock() }
        if self.key != key, let key { metrics[key]?.lastTimestamp = nil }
        self.key = key
    }

    func observe(_ timestamp: Double, acquired: Bool) {
        lock.lock()
        defer { lock.unlock() }
        guard let key else { return }
        var item = metrics[key, default: Metrics()]
        item.received += 1
        if !acquired { item.droppedWhileBusy += 1 }
        if timestamp.isFinite {
            if let last = item.lastTimestamp, timestamp > last {
                let gap = timestamp - last
                item.maxGap = max(item.maxGap, gap)
                if gap > 0.100 { item.gapsOver100ms += 1 }
            }
            item.lastTimestamp = timestamp
        }
        metrics[key] = item
    }

    func summary() -> String {
        lock.lock()
        defer { lock.unlock() }
        return metrics.sorted(by: { $0.key < $1.key }).map { key, item in
            "\(key):source=\(item.received),busy=\(item.droppedWhileBusy),sourceGapMs=\(Int(item.maxGap * 1000)),sourceGapsOver100ms=\(item.gapsOver100ms)"
        }.joined(separator: ";")
    }
}
