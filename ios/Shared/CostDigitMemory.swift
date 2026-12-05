import BotyslawShared
import CoreGraphics
import Foundation

final class CostDigitMemory {
    private let reader: RecordingCostReader

    init() {
        let bundled = Bundle.main.url(forResource: "game_digits_v1", withExtension: "txt")
            .flatMap { try? String(contentsOf: $0, encoding: .utf8) } ?? ""
        reader = RecordingCostReader(bundled: bundled, learned: RecordingStore.loadCostDigits())
    }

    func recognize(_ image: CGImage, key: String) -> String? {
        guard let pixels = Self.argb(image) else { return nil }
        if key == "hammers" {
            return reader.readHammerCounter(width: Int32(image.width), height: Int32(image.height), pixels: pixels)
        }
        if key == "mount_keys" {
            return reader.readMountKeys(width: Int32(image.width), height: Int32(image.height), pixels: pixels)
        }
        return reader.read(key: key, width: Int32(image.width), height: Int32(image.height), pixels: pixels)
    }

    func learn(_ image: CGImage, key: String, value: Int64) {
        guard let pixels = Self.argb(image),
              let samples = reader.learn(key: key, width: Int32(image.width), height: Int32(image.height),
                                         pixels: pixels, value: value) else { return }
        try? RecordingStore.saveCostDigits(samples)
    }

    private static func argb(_ image: CGImage) -> KotlinIntArray? {
        let width = image.width
        let height = image.height
        guard width > 0, height > 0, width <= 400, height <= 192 else { return nil }
        var rgba = [UInt8](repeating: 0, count: width * height * 4)
        let rendered = rgba.withUnsafeMutableBytes { buffer -> Bool in
            guard let context = CGContext(data: buffer.baseAddress, width: width, height: height, bitsPerComponent: 8,
                                          bytesPerRow: width * 4, space: CGColorSpaceCreateDeviceRGB(),
                                          bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue | CGBitmapInfo.byteOrder32Big.rawValue)
            else { return false }
            context.draw(image, in: CGRect(x: 0, y: 0, width: CGFloat(width), height: CGFloat(height)))
            return true
        }
        guard rendered else { return nil }
        let pixels = KotlinIntArray(size: Int32(width * height))
        for index in 0..<(width * height) {
            let offset = index * 4
            let rgb = Int32(rgba[offset]) << 16 | Int32(rgba[offset + 1]) << 8 | Int32(rgba[offset + 2])
            pixels.set(index: Int32(index), value: rgb | Int32(bitPattern: 0xff000000))
        }
        return pixels
    }
}
