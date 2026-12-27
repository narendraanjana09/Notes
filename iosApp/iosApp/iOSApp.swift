import SwiftUI
import AppMigrationKit
import Shared
import FirebaseCore
import FirebaseCrashlytics

@main
struct iOSApp: App {
    init() {
        FirebaseApp.configure()
        CrashReporter.shared.onError = { msg in Crashlytics.crashlytics().record(error: NSError(domain: "NotesApp", code: 1, userInfo: [NSLocalizedDescriptionKey: msg])) }
        CrashReporter.shared.onLog = { msg in Crashlytics.crashlytics().log(msg) }
        AppleSignInProvider.register(); GoogleSignInProvider.register()
        if #available(iOS 26.1, *), let status = MigrationStatus.importStatus {
            if case .failure(let error) = status { CrashReporter.shared.record(where: "phone switch: \(error)", t: nil) }
            if case .success = status { MoveNotice.shared.set(success: true) } else { MoveNotice.shared.set(success: false) }
            MigrationStatus.clearImportStatus()
        }
    }
    var body: some Scene {
        WindowGroup {
            ComposeView().ignoresSafeArea(.all)
        }
    }
}

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
