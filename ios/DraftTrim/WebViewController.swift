import UIKit
import WebKit

private final class WeakScriptMessageHandler: NSObject, WKScriptMessageHandler {
    private weak var delegate: WKScriptMessageHandler?

    init(delegate: WKScriptMessageHandler) {
        self.delegate = delegate
    }

    func userContentController(
        _ userContentController: WKUserContentController,
        didReceive message: WKScriptMessage
    ) {
        delegate?.userContentController(userContentController, didReceive: message)
    }
}

final class WebViewController: UIViewController, WKScriptMessageHandler, WKNavigationDelegate, WKUIDelegate {
    private var webView: WKWebView!
    private var webDirPath: String?
    private var isDarkMode: Bool = false
    private let lightBg = UIColor(red: 0xEE / 255.0, green: 0xF3 / 255.0, blue: 0xF8 / 255.0, alpha: 1.0)
    private let darkBg = UIColor(red: 0x0B / 255.0, green: 0x12 / 255.0, blue: 0x1B / 255.0, alpha: 1.0)
    private let impactGenerator = UIImpactFeedbackGenerator(style: .light)

    private static let exportsFolderName = "DraftTrimExports"
    private static let staleExportAgeSeconds: TimeInterval = 3600

    static func cleanupStaleExports(maxAge: TimeInterval = staleExportAgeSeconds) {
        let fm = FileManager.default
        let exportsRoot = fm.temporaryDirectory.appendingPathComponent(exportsFolderName, isDirectory: true)
        guard let entries = try? fm.contentsOfDirectory(
            at: exportsRoot,
            includingPropertiesForKeys: [.contentModificationDateKey],
            options: [.skipsHiddenFiles]
        ) else {
            return
        }
        let cutoff = Date().addingTimeInterval(-maxAge)
        for entry in entries {
            let values = try? entry.resourceValues(forKeys: [.contentModificationDateKey])
            if let modified = values?.contentModificationDate, modified < cutoff {
                try? fm.removeItem(at: entry)
            }
        }
    }

    deinit {
        webView?.configuration.userContentController.removeScriptMessageHandler(forName: "iosBridge")
    }

    override var preferredStatusBarStyle: UIStatusBarStyle {
        return isDarkMode ? .lightContent : .darkContent
    }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = lightBg
        impactGenerator.prepare()

        let contentController = WKUserContentController()
        contentController.add(WeakScriptMessageHandler(delegate: self), name: "iosBridge")

        let config = WKWebViewConfiguration()
        config.userContentController = contentController
        config.websiteDataStore = .default()
        config.defaultWebpagePreferences.allowsContentJavaScript = true
        config.allowsInlineMediaPlayback = true

        webView = WKWebView(frame: .zero, configuration: config)
        webView.translatesAutoresizingMaskIntoConstraints = false
        webView.navigationDelegate = self
        webView.uiDelegate = self
        webView.isOpaque = false
        webView.backgroundColor = .clear
        webView.scrollView.backgroundColor = .clear
        webView.scrollView.contentInsetAdjustmentBehavior = .never
        webView.scrollView.bounces = false
        webView.scrollView.alwaysBounceVertical = false

        view.addSubview(webView)
        NSLayoutConstraint.activate([
            webView.topAnchor.constraint(equalTo: view.topAnchor),
            webView.bottomAnchor.constraint(equalTo: view.bottomAnchor),
            webView.leadingAnchor.constraint(equalTo: view.leadingAnchor),
            webView.trailingAnchor.constraint(equalTo: view.trailingAnchor)
        ])

        loadBundledApp()
    }

    private func loadBundledApp() {
        let htmlUrl = Bundle.main.url(forResource: "index", withExtension: "html", subdirectory: "Web")
            ?? Bundle.main.url(forResource: "index", withExtension: "html")
        guard let url = htmlUrl else {
            webDirPath = nil
            webView.loadHTMLString("<html><body style='font-family:-apple-system;padding:40px'><h3>Error: index.html missing in bundle.</h3></body></html>", baseURL: nil)
            return
        }
        let dirUrl = url.deletingLastPathComponent()
        webDirPath = dirUrl.resolvingSymlinksInPath().standardizedFileURL.path
        webView.loadFileURL(url, allowingReadAccessTo: dirUrl)
    }

    private func sanitizeFileName(_ rawName: String, mimeType: String?) -> String {
        let lowerMime = mimeType?.lowercased() ?? ""
        let defaultExt = lowerMime.contains("spreadsheet") || lowerMime.contains("excel")
            ? "xlsx"
            : (lowerMime.contains("json") ? "json" : "pdf")
        let base = (rawName as NSString).lastPathComponent
        let rawExt = (base as NSString).pathExtension.lowercased()
        let allowedExt = CharacterSet(charactersIn: "abcdefghijklmnopqrstuvwxyz0123456789")
        let cleanExt = String(rawExt.unicodeScalars.filter { allowedExt.contains($0) })
        let ext = (cleanExt.isEmpty || cleanExt.count > 8) ? defaultExt : cleanExt

        let rawStem = rawExt.isEmpty ? base : (base as NSString).deletingPathExtension
        let allowedStem = CharacterSet(charactersIn: "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789._-")
        let filteredStem = String(rawStem.unicodeScalars.map { allowedStem.contains($0) ? Character($0) : "-" })
            .trimmingCharacters(in: CharacterSet(charactersIn: ".-"))
        let hasAlnum = filteredStem.unicodeScalars.contains { CharacterSet.alphanumerics.contains($0) }
        var stem = hasAlnum ? filteredStem : "export"

        // Clamp UTF-8 byte length well below POSIX NAME_MAX (255 bytes)
        let maxStemBytes = 200
        if stem.utf8.count > maxStemBytes {
            var truncated = ""
            var byteCount = 0
            for ch in stem {
                let chBytes = String(ch).utf8.count
                if byteCount + chBytes > maxStemBytes { break }
                truncated.append(ch)
                byteCount += chBytes
            }
            stem = truncated.trimmingCharacters(in: CharacterSet(charactersIn: ".-"))
            if stem.isEmpty { stem = "export" }
        }
        return "\(stem).\(ext)"
    }

    private var canPresentModal: Bool {
        return presentedViewController == nil && view.window != nil && !isBeingDismissed
    }

    // MARK: - WKScriptMessageHandler (iosBridge)
    func userContentController(
        _ userContentController: WKUserContentController,
        didReceive message: WKScriptMessage
    ) {
        guard message.name == "iosBridge",
              let body = message.body as? [String: Any],
              let action = body["action"] as? String else {
            return
        }

        switch action {
        case "setTheme":
            let dark = (body["isDark"] as? Bool) ?? false
            isDarkMode = dark
            view.backgroundColor = dark ? darkBg : lightBg
            overrideUserInterfaceStyle = dark ? .dark : .light
            setNeedsStatusBarAppearanceUpdate()

        case "copyText":
            if let text = body["text"] as? String {
                UIPasteboard.general.string = text
            }

        case "haptic":
            impactGenerator.impactOccurred()
            impactGenerator.prepare()

        case "print":
            presentAirPrint()

        case "shareFile":
            guard let base64 = body["base64"] as? String,
                  let data = Data(base64Encoded: base64, options: .ignoreUnknownCharacters) else {
                return
            }
            let mimeType = body["mimeType"] as? String
            let rawName = (body["fileName"] as? String) ?? ""
            let safeName = sanitizeFileName(rawName, mimeType: mimeType)
            presentShareSheet(data: data, fileName: safeName)

        default:
            break
        }
    }

    private func presentShareSheet(data: Data, fileName: String) {
        guard canPresentModal else { return }
        WebViewController.cleanupStaleExports()
        let fm = FileManager.default
        let exportDir = fm.temporaryDirectory
            .appendingPathComponent(WebViewController.exportsFolderName, isDirectory: true)
            .appendingPathComponent(UUID().uuidString, isDirectory: true)
        let fileUrl = exportDir.appendingPathComponent(fileName)
        do {
            try fm.createDirectory(at: exportDir, withIntermediateDirectories: true)
            try data.write(to: fileUrl, options: .atomic)
            let activityVC = UIActivityViewController(activityItems: [fileUrl], applicationActivities: nil)
            if let pop = activityVC.popoverPresentationController {
                pop.sourceView = view
                pop.sourceRect = CGRect(x: view.bounds.midX, y: view.bounds.maxY - 80, width: 1, height: 1)
                pop.permittedArrowDirections = [.down]
            }
            present(activityVC, animated: true)
        } catch {
            try? fm.removeItem(at: exportDir)
            guard canPresentModal else { return }
            let alert = UIAlertController(title: "Export Failed", message: error.localizedDescription, preferredStyle: .alert)
            alert.addAction(UIAlertAction(title: "OK", style: .default))
            present(alert, animated: true)
        }
    }

    private func presentAirPrint() {
        guard UIPrintInteractionController.isPrintingAvailable, canPresentModal else { return }
        let controller = UIPrintInteractionController.shared
        let info = UIPrintInfo(dictionary: nil)
        info.outputType = .general
        info.jobName = "Draft Survey Report"
        controller.printInfo = info
        controller.printFormatter = webView.viewPrintFormatter()
        if UIDevice.current.userInterfaceIdiom == .pad {
            let rect = CGRect(x: view.bounds.midX, y: view.bounds.maxY - 80, width: 1, height: 1)
            controller.present(from: rect, in: view, animated: true, completionHandler: nil)
        } else {
            controller.present(animated: true, completionHandler: nil)
        }
    }

    // MARK: - WKNavigationDelegate
    func webView(
        _ webView: WKWebView,
        decidePolicyFor navigationAction: WKNavigationAction,
        decisionHandler: @escaping (WKNavigationActionPolicy) -> Void
    ) {
        guard let url = navigationAction.request.url else {
            decisionHandler(.cancel)
            return
        }
        if url.isFileURL {
            guard let allowedDir = webDirPath else {
                decisionHandler(.cancel)
                return
            }
            let targetPath = url.resolvingSymlinksInPath().standardizedFileURL.path
            let allowed = (targetPath == allowedDir) || targetPath.hasPrefix(allowedDir + "/")
            decisionHandler(allowed ? .allow : .cancel)
            return
        }
        if url.scheme == "about" || url.scheme == "blob" || url.scheme == "data" {
            decisionHandler(.allow)
            return
        }
        if url.scheme == "http" || url.scheme == "https" {
            UIApplication.shared.open(url, options: [:], completionHandler: nil)
            decisionHandler(.cancel)
            return
        }
        decisionHandler(.cancel)
    }

    // MARK: - WKUIDelegate
    func webView(
        _ webView: WKWebView,
        runJavaScriptAlertPanelWithMessage message: String,
        initiatedByFrame frame: WKFrameInfo,
        completionHandler: @escaping () -> Void
    ) {
        guard canPresentModal else {
            completionHandler()
            return
        }
        let alert = UIAlertController(title: "Draft & Trim", message: message, preferredStyle: .alert)
        alert.addAction(UIAlertAction(title: "OK", style: .default) { _ in completionHandler() })
        present(alert, animated: true)
    }

    func webView(
        _ webView: WKWebView,
        runJavaScriptConfirmPanelWithMessage message: String,
        initiatedByFrame frame: WKFrameInfo,
        completionHandler: @escaping (Bool) -> Void
    ) {
        guard canPresentModal else {
            completionHandler(false)
            return
        }
        let alert = UIAlertController(title: "Draft & Trim", message: message, preferredStyle: .alert)
        alert.addAction(UIAlertAction(title: "Cancel", style: .cancel) { _ in completionHandler(false) })
        alert.addAction(UIAlertAction(title: "OK", style: .default) { _ in completionHandler(true) })
        present(alert, animated: true)
    }
}
