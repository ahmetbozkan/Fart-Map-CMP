import SwiftUI
import GoogleSignIn
import Shared

@main
struct iOSApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate

    var body: some Scene {
        WindowGroup {
            ContentView()
                .onOpenURL { url in
                    // fartmap:// deep links (STORY-01-08-04) go to shared; everything else is the GoogleSignIn
                    // redirect (reversed client id scheme).
                    if url.scheme?.lowercased() == "fartmap" {
                        DeepLinksKt.openDeepLink(url: url.absoluteString)
                    } else {
                        _ = GIDSignIn.sharedInstance.handle(url)
                    }
                }
        }
    }
}
