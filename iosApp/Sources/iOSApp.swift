import SwiftUI
import BackgroundTasks
import ComposeApp

/// The background check behind the alerts (IosAlerts.kt). The identifier is
/// also listed under BGTaskSchedulerPermittedIdentifiers in project.yml.
private let alertsTaskId = "io.github.muhatuf.lhgo.alerts"

final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(_ application: UIApplication,
                     didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        // iOS wants background tasks registered before the app finishes launching.
        BGTaskScheduler.shared.register(forTaskWithIdentifier: alertsTaskId, using: nil) { task in
            AppDelegate.scheduleAlerts()   // ask for the next one first
            task.expirationHandler = { IosAlerts.shared.cancel() }
            IosAlerts.shared.check { ok in task.setTaskCompleted(success: ok.boolValue) }
        }
        // Each time the app goes to the background, ask iOS for the next check.
        NotificationCenter.default.addObserver(forName: UIApplication.didEnterBackgroundNotification,
                                               object: nil, queue: .main) { _ in AppDelegate.scheduleAlerts() }
        return true
    }

    /// Not before 30 minutes from now: iOS picks the moment, from how the app is used.
    static func scheduleAlerts() {
        guard IosAlerts.shared.enabled else { return }
        let request = BGAppRefreshTaskRequest(identifier: alertsTaskId)
        request.earliestBeginDate = Date(timeIntervalSinceNow: 30 * 60)
        // Fails on the simulator and when Background App Refresh is off: nothing to do then.
        try? BGTaskScheduler.shared.submit(request)
    }
}

@main
struct iOSApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) var appDelegate

    var body: some Scene {
        WindowGroup {
            ComposeView()
                .ignoresSafeArea()
        }
    }
}

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
