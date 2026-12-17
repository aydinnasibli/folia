import FoliaCore
import SwiftUI
import UIKit

final class AppDelegate: NSObject, UIApplicationDelegate {
    /// The reader's rotation lock; free rotation everywhere else.
    static var orientations: UIInterfaceOrientationMask = UIDevice.current.userInterfaceIdiom == .pad ? .all : .allButUpsideDown

    func application(_ application: UIApplication, supportedInterfaceOrientationsFor window: UIWindow?) -> UIInterfaceOrientationMask {
        Self.orientations
    }
}

@main
struct FoliaApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var delegate
    @Environment(\.scenePhase) private var phase
    @State private var noted = false

    init() {
        let model = AppModel.shared
        CrashGuard.install(model.storage)
        CrashGuard.noteLastRun(model.crashLog)
        model.start()
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                .onOpenURL { OpenWith.open($0) }
        }
        .onChange(of: phase) { _, now in
            let model = AppModel.shared
            switch now {
            case .active:
                CrashGuard.setActive(true)
                model.library.countAttempt(true)
                if !noted {
                    noted = true
                    CrashDialogs.noteLastCrash()
                }
            case .inactive:
                // Swiping the app away in the app switcher ends it from here, without a background step.
                CrashGuard.setActive(false)
                Task {
                    await Task.yield()
                    model.flushAll()
                }
            case .background:
                CrashGuard.setActive(false)
                model.library.countAttempt(false)
                // The system may end the app any time in the background: what's pending is saved,
                // after the reader has saved its place (it hears of this too).
                Task {
                    await Task.yield()
                    model.flushAll()
                }
            @unknown default:
                break
            }
        }
    }
}

struct RootView: View {
    @Environment(\.colorScheme) private var scheme
    @State private var router = Router.shared

    var body: some View {
        let c = AppColors.of(scheme)
        NavigationStack(path: $router.path) {
            LibraryView()
                .navigationDestination(for: Route.self) { r in
                    switch r {
                    case .book(let id): BookDetailsView(id: id)
                    case .notes: NotesView()
                    }
                }
        }
        .tint(c.accent)
        .fullScreenCover(item: $router.reader) { r in
            ReaderScreen(route: r, systemDark: scheme == .dark)
        }
        .onChange(of: router.screenPath, initial: true) { _, p in AppModel.shared.crashLog.screen = p }
    }
}
