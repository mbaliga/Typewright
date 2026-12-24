// SPDX-License-Identifier: FSL-1.1-ALv2

import SwiftUI
import TypewrightKit

/// The whole native shell: it hands the app its font compiler, hosts the Compose Multiplatform app and flushes the open project
/// whenever the scene leaves the foreground. No screen is designed here (CLAUDE.md law 6).
@main
struct TypewrightIosApp: App {
    @Environment(\.scenePhase) private var scenePhase

    init() {
        MainViewControllerKt.connectFontCompiler(
            version: { taken(typewright_fontc_version()) },
            compile: { source, output in taken(typewright_fontc_compile(source, output)) },
            check: { font, name in taken(typewright_fontc_check(font, name)) },
            stopChecking: { typewright_fontc_stop_checking() }
        )
    }

    var body: some Scene {
        WindowGroup {
            ComposeHost()
                .ignoresSafeArea(.all)
        }
        .onChange(of: scenePhase) { phase in
            if phase != .active {
                MainViewControllerKt.flushWorkspace()
            }
        }
    }
}

/// What a function of the font compiler (native/fontc-jni) answered, copied and given back to it.
private func taken(_ text: UnsafeMutablePointer<CChar>?) -> String? {
    defer { typewright_fontc_free(text) }
    return text.map { String(cString: $0) }
}

private struct ComposeHost: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.mainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
