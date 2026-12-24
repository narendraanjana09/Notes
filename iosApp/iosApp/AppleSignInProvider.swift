import AuthenticationServices
import CryptoKit
import Shared
import UIKit

/// Bridges "Sign in with Apple" to the shared Kotlin code. Returns (identityToken, rawNonce, name).
final class AppleSignInProvider: NSObject, ASAuthorizationControllerDelegate, ASAuthorizationControllerPresentationContextProviding {
    static let shared = AppleSignInProvider()
    private var onToken: ((String, String, String) -> Void)?
    private var onCancel: (() -> Void)?
    private var onError: ((String) -> Void)?
    private var rawNonce = ""

    static func register() {
        AppleSignIn.shared.provider = { token, cancel, error in
            DispatchQueue.main.async {
                AppleSignInProvider.shared.start(
                    onToken: { t, n, name in _ = token(t, n, name) }, onCancel: { _ = cancel() }, onError: { m in _ = error(m) })
            }
        }
    }

    func start(onToken: @escaping (String, String, String) -> Void, onCancel: @escaping () -> Void, onError: @escaping (String) -> Void) {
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
        // Apple gives the name only the first time someone signs in.
        let name = cred.fullName.map { PersonNameComponentsFormatter().string(from: $0) } ?? ""
        onToken?(token, rawNonce, name)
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


/// "Continue with Google" on iOS: Google's OAuth (authorization code + PKCE) in a system web sheet, no SDK needed.
/// Uses the iOS OAuth client from GoogleService-Info.plist; the result is a Google ID token for Firebase.
final class GoogleSignInProvider: NSObject, ASWebAuthenticationPresentationContextProviding {
    static let shared = GoogleSignInProvider()
    private static let clientId = "1018363210699-dobgcrhq1ki15dbbc76iavlkg445eb8t.apps.googleusercontent.com"
    private static let scheme = "com.googleusercontent.apps.1018363210699-dobgcrhq1ki15dbbc76iavlkg445eb8t"
    private var session: ASWebAuthenticationSession?

    static func register() {
        IosGoogleSignIn.shared.provider = { token, cancel, error in
            DispatchQueue.main.async {
                GoogleSignInProvider.shared.start(
                    onToken: { t in _ = token(t) }, onCancel: { _ = cancel() }, onError: { m in _ = error(m) })
            }
        }
    }

    func start(onToken: @escaping (String) -> Void, onCancel: @escaping () -> Void, onError: @escaping (String) -> Void) {
        let verifier = Self.randomString(64)
        let challenge = Self.base64url(Data(SHA256.hash(data: Data(verifier.utf8))))
        let redirect = "\(Self.scheme):/oauth2redirect"
        var c = URLComponents(string: "https://accounts.google.com/o/oauth2/v2/auth")!
        c.queryItems = [
            .init(name: "client_id", value: Self.clientId), .init(name: "redirect_uri", value: redirect),
            .init(name: "response_type", value: "code"), .init(name: "scope", value: "openid email profile"),
            .init(name: "code_challenge", value: challenge), .init(name: "code_challenge_method", value: "S256"),
        ]
        let s = ASWebAuthenticationSession(url: c.url!, callbackURLScheme: Self.scheme) { url, err in
            self.session = nil
            if let e = err as? ASWebAuthenticationSessionError, e.code == .canceledLogin { onCancel(); return }
            guard err == nil, let url = url,
                  let code = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems?.first(where: { $0.name == "code" })?.value else {
                NSLog("NotesAuth: google auth sheet failed: %@ url=%@", String(describing: err), String(describing: url)); onError(err?.localizedDescription ?? "No code"); return
            }
            self.exchange(code: code, verifier: verifier, redirect: redirect, onToken: onToken, onError: onError)
        }
        s.presentationContextProvider = self
        s.prefersEphemeralWebBrowserSession = false
        session = s
        if !s.start() { session = nil; onError("Could not open Google sign-in.") }
    }

    private func exchange(code: String, verifier: String, redirect: String, onToken: @escaping (String) -> Void, onError: @escaping (String) -> Void) {
        var req = URLRequest(url: URL(string: "https://oauth2.googleapis.com/token")!)
        req.httpMethod = "POST"
        req.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
        let body = ["client_id": Self.clientId, "code": code, "code_verifier": verifier, "grant_type": "authorization_code", "redirect_uri": redirect]
        req.httpBody = body.map { "\($0.key)=\($0.value.addingPercentEncoding(withAllowedCharacters: .alphanumerics) ?? "")" }.joined(separator: "&").data(using: .utf8)
        URLSession.shared.dataTask(with: req) { data, _, err in
            DispatchQueue.main.async {
                guard err == nil, let data = data,
                      let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
                      let idToken = json["id_token"] as? String else { NSLog("NotesAuth: google token exchange failed: %@ body=%@", String(describing: err), String(data: data ?? Data(), encoding: .utf8) ?? ""); onError(err?.localizedDescription ?? "No token"); return }
                onToken(idToken)
            }
        }.resume()
    }

    func presentationAnchor(for session: ASWebAuthenticationSession) -> ASPresentationAnchor {
        UIApplication.shared.connectedScenes.compactMap { ($0 as? UIWindowScene)?.keyWindow }.first ?? ASPresentationAnchor()
    }

    private static func randomString(_ n: Int) -> String {
        let chars = Array("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~")
        return String((0..<n).map { _ in chars[Int.random(in: 0..<chars.count)] })
    }
    private static func base64url(_ d: Data) -> String {
        d.base64EncodedString().replacingOccurrences(of: "+", with: "-").replacingOccurrences(of: "/", with: "_").replacingOccurrences(of: "=", with: "")
    }
}
