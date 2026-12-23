import PhotosUI
import Shared
import UIKit
import VisionKit

/// Native receipt capture with VisionKit's document camera (edge detection + perspective correction).
/// The iOS Simulator has no camera, so it uses the system photo picker instead.
final class VisionKitReceiptScanner: NSObject, ReceiptScannerBridge {
    private var completion: ((Data?, String?) -> Void)?

    func scanReceipt(onResult: @escaping (Data?, String?) -> Void) {
        guard let presenter = UIApplication.shared.topViewController else {
            onResult(nil, "No screen to present the scanner")
            return
        }
        completion = onResult
        if Self.canUseCamera {
            let camera = VNDocumentCameraViewController()
            camera.delegate = self
            presenter.present(camera, animated: true)
        } else {
            var configuration = PHPickerConfiguration()
            configuration.filter = .images
            configuration.selectionLimit = 1
            let picker = PHPickerViewController(configuration: configuration)
            picker.delegate = self
            presenter.present(picker, animated: true)
        }
    }

    // The Simulator reports the document camera as supported, but it can never capture anything.
    private static var canUseCamera: Bool {
        #if targetEnvironment(simulator)
            return false
        #else
            return VNDocumentCameraViewController.isSupported
        #endif
    }

    fileprivate func finish(_ data: Data?, _ error: String?) {
        let callback = completion
        completion = nil
        callback?(data, error)
    }
}

extension VisionKitReceiptScanner: VNDocumentCameraViewControllerDelegate {
    func documentCameraViewController(_ controller: VNDocumentCameraViewController, didFinishWith scan: VNDocumentCameraScan) {
        let image = scan.pageCount > 0 ? scan.imageOfPage(at: 0) : nil
        controller.dismiss(animated: true) {
            self.finish(image.flatMap(ReceiptJpeg.encode), image == nil ? "No page was captured" : nil)
        }
    }

    func documentCameraViewControllerDidCancel(_ controller: VNDocumentCameraViewController) {
        controller.dismiss(animated: true) { self.finish(nil, nil) }
    }

    func documentCameraViewController(_ controller: VNDocumentCameraViewController, didFailWithError error: Error) {
        controller.dismiss(animated: true) { self.finish(nil, error.localizedDescription) }
    }
}

extension VisionKitReceiptScanner: PHPickerViewControllerDelegate {
    func picker(_ picker: PHPickerViewController, didFinishPicking results: [PHPickerResult]) {
        picker.dismiss(animated: true)
        guard let provider = results.first?.itemProvider, provider.canLoadObject(ofClass: UIImage.self) else {
            finish(nil, nil)
            return
        }
        provider.loadObject(ofClass: UIImage.self) { object, error in
            DispatchQueue.main.async {
                if let image = object as? UIImage {
                    self.finish(ReceiptJpeg.encode(image), nil)
                } else {
                    self.finish(nil, error?.localizedDescription ?? "Could not load the photo")
                }
            }
        }
    }
}

enum ReceiptJpeg {
    /// Downscales to at most 2000 px on the long edge and encodes as JPEG to keep receipts small.
    static func encode(_ image: UIImage) -> Data? {
        let longest = max(image.size.width, image.size.height)
        let scale = longest > 0 ? min(1, 2000 / longest) : 1
        let size = CGSize(width: image.size.width * scale, height: image.size.height * scale)
        let format = UIGraphicsImageRendererFormat.default()
        format.scale = 1
        let resized = UIGraphicsImageRenderer(size: size, format: format).image { _ in
            image.draw(in: CGRect(origin: .zero, size: size))
        }
        return resized.jpegData(compressionQuality: 0.8)
    }
}

extension UIApplication {
    /// The view controller currently on screen, used to present native sheets above Compose.
    var topViewController: UIViewController? {
        let scenes = connectedScenes.compactMap { $0 as? UIWindowScene }
        let scene = scenes.first { $0.activationState == .foregroundActive } ?? scenes.first
        var top = scene?.windows.first { $0.isKeyWindow }?.rootViewController
        while let presented = top?.presentedViewController {
            top = presented
        }
        return top
    }
}
