import AppKit
import ScreenCaptureKit
import Foundation

@main struct Mirror {
    @MainActor static func main() async {
        do {
            _ = NSApplication.shared
            guard CGPreflightScreenCaptureAccess() else { throw NSError(domain: "permission", code: 1) }
            let content = try await SCShareableContent.excludingDesktopWindows(true, onScreenWindowsOnly: true)
            let windows = content.windows.filter { $0.isOnScreen }
            let games = windows.filter { $0.owningApplication?.bundleIdentifier == "com.playstation.RemotePlay" && $0.title == "Remote Play" }
            // Use the observed main game window only, never an account dialog or entire desktop.
            guard games.count == 1, let game = games.first else {
                print("{\"layers\":[],\"ready\":false}"); return
            }
            let inset = Double(CommandLine.arguments.dropFirst().first ?? "28") ?? 28
            guard inset >= 0, inset <= 100 else { throw NSError(domain: "inset", code: 1) }
            let frame = CGRect(x: game.frame.minX, y: game.frame.minY + inset,
                               width: game.frame.width, height: game.frame.height - inset)
            guard frame.width > 100, frame.height > 100 else { throw NSError(domain: "frame", code: 1) }
            let overlays = windows.filter {
                $0.owningApplication?.bundleIdentifier == "th.leonidasub.app" &&
                ($0.title == "Leonida Sub TH overlay" || $0.title == "Leonida Sub TH overlay history") &&
                $0.frame.intersects(frame)
            }.sorted { $0.windowID < $1.windowID }
            guard overlays.count <= 8 else { throw NSError(domain: "bound", code: 1) }
            var layers: [[String: Any]] = []
            for window in overlays {
                let intersection = window.frame.intersection(frame)
                guard window.frame.width <= 2560, window.frame.height <= 1440 else { continue }
                let config = SCStreamConfiguration()
                config.width = max(1, Int(window.frame.width * 2))
                config.height = max(1, Int(window.frame.height * 2))
                guard config.width * config.height <= 2_073_600 else { continue }
                config.showsCursor = false; config.ignoreShadowsSingleWindow = true
                let background = CGColor(red: 0, green: 0, blue: 0, alpha: 0)
                config.backgroundColor = background
                defer { withExtendedLifetime(background) {} }
                let image = try await SCScreenshotManager.captureImage(
                    contentFilter: SCContentFilter(desktopIndependentWindow: window), configuration: config)
                let scaleX = Double(image.width) / window.frame.width
                let scaleY = Double(image.height) / window.frame.height
                let crop = CGRect(x: (intersection.minX - window.frame.minX) * scaleX,
                    y: (intersection.minY - window.frame.minY) * scaleY,
                    width: intersection.width * scaleX, height: intersection.height * scaleY).integral
                guard let clipped = image.cropping(to: crop),
                    let png = NSBitmapImageRep(cgImage: clipped).representation(using: .png, properties: [:]),
                    png.count <= 262144 else { throw NSError(domain: "image", code: 1) }
                layers.append(["x": (intersection.minX - frame.minX) / frame.width,
                               "y": (intersection.minY - frame.minY) / frame.height,
                               "width": intersection.width / frame.width,
                               "height": intersection.height / frame.height,
                               "png": png.base64EncodedString()])
            }
            let result: [String: Any] = ["layers": layers, "ready": true, "aspect": frame.width / frame.height]
            let data = try JSONSerialization.data(withJSONObject: result, options: [.sortedKeys])
            print(String(data: data, encoding: .utf8)!)
        } catch {
            // No private window titles, image data or dialogue in errors.
            let failure = error as NSError
            fputs("Overlay capture failed (\(failure.domain) / \(failure.code)); check Screen Recording and visible Remote Play.\n", stderr)
            exit(1)
        }
    }
}
