import CoreGraphics
import CoreVideo
import Foundation

/// Samples display-space pixel centers from the source buffer without a GPU readback.
struct InventoryPixelSampler {
    private struct Layout: Equatable {
        let width: Int
        let height: Int
        let stride: Int
        let bytesPerPixel: Int
        let orientation: Int32
    }

    private var mappedLayout: Layout?
    private var columns: [Int] = []
    private var rows: [Int] = []
    private static let videoLuma = (0...255).map { UInt8(clamping: ($0 - 16) * 255 / 219) }

    mutating func crop(_ pixels: CVPixelBuffer, orientation: Int32, region: CGRect,
                       width: Int, height: Int) -> Data? {
        guard [1, 3, 6, 8].contains(orientation), width > 0, height > 0 else { return nil }
        let format = CVPixelBufferGetPixelFormatType(pixels)
        let packed = format == kCVPixelFormatType_32BGRA
        let videoRange = format == kCVPixelFormatType_420YpCbCr8BiPlanarVideoRange
        guard packed || videoRange || format == kCVPixelFormatType_420YpCbCr8BiPlanarFullRange else { return nil }
        guard CVPixelBufferLockBaseAddress(pixels, .readOnly) == kCVReturnSuccess else { return nil }
        defer { CVPixelBufferUnlockBaseAddress(pixels, .readOnly) }

        let base = packed ? CVPixelBufferGetBaseAddress(pixels) : CVPixelBufferGetBaseAddressOfPlane(pixels, 0)
        guard let base else { return nil }
        let layout = Layout(
            width: packed ? CVPixelBufferGetWidth(pixels) : CVPixelBufferGetWidthOfPlane(pixels, 0),
            height: packed ? CVPixelBufferGetHeight(pixels) : CVPixelBufferGetHeightOfPlane(pixels, 0),
            stride: packed ? CVPixelBufferGetBytesPerRow(pixels) : CVPixelBufferGetBytesPerRowOfPlane(pixels, 0),
            bytesPerPixel: packed ? 4 : 1, orientation: orientation
        )
        let rotated = orientation == 6 || orientation == 8
        guard layout.width > 0, layout.height > 0, layout.stride >= layout.width * layout.bytesPerPixel,
              rotated ? layout.width >= layout.height : layout.height >= layout.width else { return nil }

        if mappedLayout != layout {
            map(layout, region: region, width: width, height: height)
        }
        let source = base.assumingMemoryBound(to: UInt8.self)
        var gray = Data(count: width * height)
        gray.withUnsafeMutableBytes { output in
            let destination = output.bindMemory(to: UInt8.self)
            for y in 0..<height {
                let row = rows[y]
                let target = y * width
                for x in 0..<width {
                    let offset = row + columns[x]
                    if packed {
                        let blue = Int(source[offset])
                        let green = Int(source[offset + 1])
                        let red = Int(source[offset + 2])
                        destination[target + x] = UInt8((299 * red + 587 * green + 114 * blue) / 1000)
                    } else {
                        let luma = source[offset]
                        destination[target + x] = videoRange ? Self.videoLuma[Int(luma)] : luma
                    }
                }
            }
        }
        return gray
    }

    private mutating func map(_ layout: Layout, region: CGRect, width: Int, height: Int) {
        let xCoordinates = (0..<width).map { region.minX + (CGFloat($0) + 0.5) * region.width / CGFloat(width) }
        let yCoordinates = (0..<height).map { 1 - region.maxY + (CGFloat($0) + 0.5) * region.height / CGFloat(height) }
        func column(_ value: CGFloat) -> Int {
            min(layout.width - 1, max(0, Int(value * CGFloat(layout.width)))) * layout.bytesPerPixel
        }
        func row(_ value: CGFloat) -> Int {
            min(layout.height - 1, max(0, Int(value * CGFloat(layout.height)))) * layout.stride
        }
        switch layout.orientation {
        case 3:
            columns = xCoordinates.map { column(1 - $0) }
            rows = yCoordinates.map { row(1 - $0) }
        case 6:
            columns = xCoordinates.map { row(1 - $0) }
            rows = yCoordinates.map { column($0) }
        case 8:
            columns = xCoordinates.map { row($0) }
            rows = yCoordinates.map { column(1 - $0) }
        default:
            columns = xCoordinates.map(column)
            rows = yCoordinates.map(row)
        }
        mappedLayout = layout
    }
}
