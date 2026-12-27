// Prints the text Vision reads from a screenshot, one line per observation.
// Used by check-watch-e2e.sh to assert what the watch app shows on the simulator.
import AppKit
import Vision

guard CommandLine.arguments.count >= 2 else {
    FileHandle.standardError.write(Data("usage: ocr.swift <image>\n".utf8))
    exit(2)
}
let url = URL(fileURLWithPath: CommandLine.arguments[1])
guard let image = NSImage(contentsOf: url),
      let source = image.cgImage(forProposedRect: nil, context: nil, hints: nil) else {
    FileHandle.standardError.write(Data("could not read \(url.path)\n".utf8))
    exit(2)
}
// Watch screenshots are small; upscaling helps Vision read the labels.
let scale = 3
let width = source.width * scale
let height = source.height * scale
guard let context = CGContext(data: nil, width: width, height: height, bitsPerComponent: 8,
                              bytesPerRow: 0, space: CGColorSpaceCreateDeviceRGB(),
                              bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue) else {
    exit(2)
}
context.interpolationQuality = .high
context.draw(source, in: CGRect(x: 0, y: 0, width: width, height: height))
guard let scaled = context.makeImage() else { exit(2) }
let request = VNRecognizeTextRequest()
request.recognitionLevel = .accurate
request.usesLanguageCorrection = false
let handler = VNImageRequestHandler(cgImage: scaled, options: [:])
try handler.perform([request])
for observation in request.results ?? [] {
    if let candidate = observation.topCandidates(1).first {
        print(candidate.string)
    }
}
