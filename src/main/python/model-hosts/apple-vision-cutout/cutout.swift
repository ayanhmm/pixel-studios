// Cuts the subject out of a picture with Apple Vision (built into macOS 14+, runs on the Neural Engine).
// Usage: cutout <input image> <output.png> [--crop]
//   --crop  trims the result to the subject's own box (no empty transparent margin)
// Exit codes: 0 ok, 1 bad arguments or unreadable input, 2 no subject found, 3 Vision or writing failed.
import Foundation
import Vision
import CoreImage
import ImageIO
import UniformTypeIdentifiers

let args = CommandLine.arguments
guard args.count >= 3 else {
    FileHandle.standardError.write("usage: cutout <input image> <output.png> [--crop]\n".data(using: .utf8)!)
    exit(1)
}
let input = URL(fileURLWithPath: args[1]), output = URL(fileURLWithPath: args[2])
let crop = args.dropFirst(3).contains("--crop")

guard let src = CGImageSourceCreateWithURL(input as CFURL, nil),
      let cg = CGImageSourceCreateImageAtIndex(src, 0, [kCGImageSourceShouldCacheImmediately: true] as CFDictionary) else {
    FileHandle.standardError.write("can't read the picture\n".data(using: .utf8)!)
    exit(1)
}
// keep the photo's orientation (phone photos are often stored sideways)
let props = CGImageSourceCopyPropertiesAtIndex(src, 0, nil) as? [CFString: Any]
let orient = CGImagePropertyOrientation(rawValue: (props?[kCGImagePropertyOrientation] as? UInt32) ?? 1) ?? .up

let request = VNGenerateForegroundInstanceMaskRequest()
let handler = VNImageRequestHandler(cgImage: cg, orientation: orient, options: [:])
do {
    try handler.perform([request])
    guard let result = request.results?.first, !result.allInstances.isEmpty else {
        FileHandle.standardError.write("no subject found\n".data(using: .utf8)!)
        exit(2)
    }
    let buffer = try result.generateMaskedImage(ofInstances: result.allInstances, from: handler, croppedToInstancesExtent: crop)
    let ci = CIImage(cvPixelBuffer: buffer)
    let ctx = CIContext()
    guard let space = CGColorSpace(name: CGColorSpace.sRGB) else { exit(3) }
    try ctx.writePNGRepresentation(of: ci, to: output, format: .RGBA8, colorSpace: space)
    // report the subjects found and the size, as JSON on stdout
    print("{\"ok\": true, \"subjects\": \(result.allInstances.count), \"width\": \(Int(ci.extent.width)), \"height\": \(Int(ci.extent.height))}")
} catch {
    FileHandle.standardError.write("vision failed: \(error)\n".data(using: .utf8)!)
    exit(3)
}
