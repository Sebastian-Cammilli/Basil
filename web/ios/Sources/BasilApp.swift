import SwiftUI
import WebKit
import UserNotifications
import AVFoundation

@main
struct BasilApp: App {
    @StateObject private var host = WebHost()
    var body: some Scene {
        WindowGroup {
            BasilWebView(host: host)
                .ignoresSafeArea()
                // basil://import?text=… (from the "Copy for Basil" Shortcut or the share sheet)
                .onOpenURL { url in host.handle(url) }
        }
    }
}

final class WebHost: ObservableObject {
    let bridge = Bridge()
    func handle(_ url: URL) {
        guard url.scheme == "basil", let c = URLComponents(url: url, resolvingAgainstBaseURL: false) else { return }
        var text = c.queryItems?.first(where: { $0.name == "text" })?.value
        if text == nil, (c.host == "import" || c.path == "import" || c.path == "/import") { text = UIPasteboard.general.string }
        guard let t = text else { return }
        bridge.callJS("window.basilImport", t)
    }
}

/// The bundled web app in a WKWebView, plus what Basil can't do as a web app on iPhone:
/// notifications (timers and reminders), the native barcode scanner, the share sheet, and basil:// links.
struct BasilWebView: UIViewRepresentable {
    let host: WebHost

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.websiteDataStore = .default()
        config.allowsInlineMediaPlayback = true
        config.userContentController.add(host.bridge, name: "basil")
        let web = WKWebView(frame: .zero, configuration: config)
        web.scrollView.contentInsetAdjustmentBehavior = .never
        web.uiDelegate = host.bridge
        web.navigationDelegate = host.bridge
        host.bridge.web = web
        if let index = Bundle.main.url(forResource: "index", withExtension: "html", subdirectory: "Web") {
            web.loadFileURL(index, allowingReadAccessTo: index.deletingLastPathComponent())
        }
        UNUserNotificationCenter.current().delegate = host.bridge
        return web
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {}
}

final class Bridge: NSObject, WKScriptMessageHandler, WKUIDelegate, WKNavigationDelegate, UNUserNotificationCenterDelegate {
    weak var web: WKWebView?
    private var loaded = false
    private var pending: [String] = []

    /// Calls a JS function with one string argument (queued until the page has loaded).
    func callJS(_ fn: String, _ arg: String) {
        let data = try? JSONSerialization.data(withJSONObject: [arg])
        let json = data.flatMap { String(data: $0, encoding: .utf8) } ?? "[\"\"]"
        let js = "\(fn) && \(fn).apply(null, \(json));"
        DispatchQueue.main.async {
            if self.loaded { self.web?.evaluateJavaScript(js) } else { self.pending.append(js) }
        }
    }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        // give the app a moment to load its data before handing over a shared recipe
        DispatchQueue.main.asyncAfter(deadline: .now() + 1.0) {
            self.loaded = true
            self.pending.forEach { webView.evaluateJavaScript($0) }
            self.pending.removeAll()
        }
    }

    func userContentController(_ ucc: WKUserContentController, didReceive message: WKScriptMessage) {
        guard let m = message.body as? [String: Any], let type = m["type"] as? String else { return }
        switch type {
        case "timer":
            notify(id: (m["id"] as? String) ?? UUID().uuidString, title: "⏰ " + ((m["title"] as? String) ?? "Basil"),
                   body: (m["body"] as? String) ?? "", trigger: UNTimeIntervalNotificationTrigger(timeInterval: max(1, (m["seconds"] as? Double) ?? 60), repeats: false))
        case "cancelTimer":
            if let id = m["id"] as? String { UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: [id]) }
        case "reminders":
            // replace all of Basil's scheduled reminders with this week's
            let items = (m["items"] as? [[String: Any]]) ?? []
            let center = UNUserNotificationCenter.current()
            center.getPendingNotificationRequests { reqs in
                center.removePendingNotificationRequests(withIdentifiers: reqs.map { $0.identifier }.filter { $0.hasPrefix("basil-rem-") })
                for it in items.prefix(60) {
                    guard let id = it["id"] as? String, let at = it["at"] as? Double else { continue }
                    let date = Date(timeIntervalSince1970: at / 1000)
                    let comps = Calendar.current.dateComponents([.year, .month, .day, .hour, .minute], from: date)
                    self.notify(id: id, title: (it["title"] as? String) ?? "Basil", body: (it["body"] as? String) ?? "",
                                trigger: UNCalendarNotificationTrigger(dateMatching: comps, repeats: false))
                }
            }
        case "scan":
            DispatchQueue.main.async { self.presentScanner() }
        case "share":
            var items: [Any] = []
            if let name = m["filename"] as? String, let text = m["text"] as? String {
                let url = FileManager.default.temporaryDirectory.appendingPathComponent(name)
                try? text.data(using: .utf8)?.write(to: url)
                items.append(url)
            } else if let text = m["text"] as? String { items.append(text) }
            DispatchQueue.main.async { self.present(UIActivityViewController(activityItems: items, applicationActivities: nil)) }
        default: break
        }
    }

    private func notify(id: String, title: String, body: String, trigger: UNNotificationTrigger) {
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound]) { ok, _ in
            guard ok else { return }
            let c = UNMutableNotificationContent()
            c.title = title
            c.body = body
            c.sound = .default
            UNUserNotificationCenter.current().add(UNNotificationRequest(identifier: id, content: c, trigger: trigger))
        }
    }

    private func present(_ vc: UIViewController) {
        guard let web = web, let root = web.window?.rootViewController else { return }
        vc.popoverPresentationController?.sourceView = web
        vc.popoverPresentationController?.sourceRect = CGRect(x: web.bounds.midX, y: web.bounds.midY, width: 1, height: 1)
        root.present(vc, animated: true)
    }

    private func presentScanner() {
        let vc = ScannerViewController()
        vc.onCode = { [weak self] code in self?.callJS("window.basilScanResult", code) }
        vc.modalPresentationStyle = .fullScreen
        present(vc)
    }

    func userNotificationCenter(_ c: UNUserNotificationCenter, willPresent n: UNNotification, withCompletionHandler done: @escaping (UNNotificationPresentationOptions) -> Void) {
        done([.banner, .sound])
    }

    @available(iOS 15.0, *)
    func webView(_ webView: WKWebView, requestMediaCapturePermissionFor origin: WKSecurityOrigin, initiatedByFrame frame: WKFrameInfo, type: WKMediaCaptureType, decisionHandler: @escaping (WKPermissionDecision) -> Void) {
        decisionHandler(.grant)
    }

    func webView(_ webView: WKWebView, runJavaScriptAlertPanelWithMessage message: String, initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping () -> Void) { completionHandler() }
}

/// The iPhone's own EAN/UPC reader (AVFoundation), with a close button.
final class ScannerViewController: UIViewController, AVCaptureMetadataOutputObjectsDelegate {
    var onCode: ((String) -> Void)?
    private let session = AVCaptureSession()
    private var done = false

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .black
        guard let cam = AVCaptureDevice.default(for: .video), let input = try? AVCaptureDeviceInput(device: cam), session.canAddInput(input) else {
            finish(nil); return
        }
        session.addInput(input)
        let out = AVCaptureMetadataOutput()
        if session.canAddOutput(out) {
            session.addOutput(out)
            out.setMetadataObjectsDelegate(self, queue: .main)
            out.metadataObjectTypes = [.ean13, .ean8, .upce].filter { out.availableMetadataObjectTypes.contains($0) }
        }
        let preview = AVCaptureVideoPreviewLayer(session: session)
        preview.frame = view.bounds
        preview.videoGravity = .resizeAspectFill
        view.layer.addSublayer(preview)
        let close = UIButton(type: .system)
        close.setTitle("✕", for: .normal)
        close.titleLabel?.font = .systemFont(ofSize: 28, weight: .semibold)
        close.tintColor = .white
        close.frame = CGRect(x: 16, y: 50, width: 56, height: 56)
        close.addTarget(self, action: #selector(cancel), for: .touchUpInside)
        view.addSubview(close)
        DispatchQueue.global(qos: .userInitiated).async { self.session.startRunning() }
    }

    @objc private func cancel() { finish(nil) }

    func metadataOutput(_ output: AVCaptureMetadataOutput, didOutput objects: [AVMetadataObject], from connection: AVCaptureConnection) {
        guard !done, let code = (objects.first as? AVMetadataMachineReadableCodeObject)?.stringValue else { return }
        UINotificationFeedbackGenerator().notificationOccurred(.success)
        finish(code)
    }

    private func finish(_ code: String?) {
        if done { return }
        done = true
        session.stopRunning()
        dismiss(animated: true) { if let c = code { self.onCode?(c) } }
    }
}
