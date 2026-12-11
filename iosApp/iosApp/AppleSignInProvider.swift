import AuthenticationServices
import CryptoKit
import Shared
import UIKit

/// Bridges "Sign in with Apple" to the shared Kotlin code. Returns (identityToken, rawNonce).
final class AppleSignInProvider: NSObject, ASAuthorizationControllerDelegate, ASAuthorizationControllerPresentationContextProviding {
    static let shared = AppleSignInProvider()
    private var onToken: ((String, String) -> Void)?
    private var onCancel: (() -> Void)?
    private var onError: ((String) -> Void)?
    private var rawNonce = ""

    static func register() {
        AppleSignIn.shared.provider = { token, cancel, error in
            DispatchQueue.main.async {
                AppleSignInProvider.shared.start(
                    onToken: { t, n in _ = token(t, n) }, onCancel: { _ = cancel() }, onError: { m in _ = error(m) })
            }
        }
    }

    func start(onToken: @escaping (String, String) -> Void, onCancel: @escaping () -> Void, onError: @escaping (String) -> Void) {
        self.onToken = onToken; self.onCancel = onCancel; self.onError = onError
        rawNonce = Self.randomNonce()
        let request = ASAuthorizationAppleIDProvider().createRequest()
        request.requestedScopes = [.fullName, .email]
        request.nonce = Self.sha256(rawNonce)
        let controller = ASAuthorizationController(authorizationRequests: [request])
        controller.delegate = self
        controller.presentationContextProvider = self
        controller.performRequests()
    }

    func presentationAnchor(for controller: ASAuthorizationController) -> ASPresentationAnchor {
        UIApplication.shared.connectedScenes.compactMap { ($0 as? UIWindowScene)?.keyWindow }.first ?? ASPresentationAnchor()
    }

    func authorizationController(controller: ASAuthorizationController, didCompleteWithAuthorization authorization: ASAuthorization) {
        guard let cred = authorization.credential as? ASAuthorizationAppleIDCredential,
              let data = cred.identityToken, let token = String(data: data, encoding: .utf8) else {
            onError?("Apple did not return an identity token."); return
        }
        onToken?(token, rawNonce)
    }

    func authorizationController(controller: ASAuthorizationController, didCompleteWithError error: Error) {
        if (error as? ASAuthorizationError)?.code == .canceled { onCancel?() } else { onError?(error.localizedDescription) }
    }

    private static func randomNonce(length: Int = 32) -> String {
        let chars = Array("0123456789ABCDEFGHIJKLMNOPQRSTUVXYZabcdefghijklmnopqrstuvwxyz-._")
        return String((0..<length).map { _ in chars[Int.random(in: 0..<chars.count)] })
    }
    private static func sha256(_ s: String) -> String {
        SHA256.hash(data: Data(s.utf8)).map { String(format: "%02x", $0) }.joined()
    }
}
