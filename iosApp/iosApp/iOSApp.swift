import SwiftUI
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
