import BackgroundTasks
import Shared

/// Background sync with BGTaskScheduler (`BGAppRefreshTask`). iOS decides when it actually runs,
/// based on how the app is used; each run schedules the next one.
final class BackgroundSyncTasks: NSObject, BackgroundSyncBridge {
    static let shared = BackgroundSyncTasks()
    static let identifier = "com.praveenpayasi.receiptvault.sync"

    func register() {
        BGTaskScheduler.shared.register(forTaskWithIdentifier: Self.identifier, using: nil) { task in
            guard let refresh = task as? BGAppRefreshTask else {
                task.setTaskCompleted(success: false)
                return
            }
            self.handle(refresh)
        }
    }

    func schedule() -> String? {
        let request = BGAppRefreshTaskRequest(identifier: Self.identifier)
        request.earliestBeginDate = Date(timeIntervalSinceNow: 15 * 60)
        do {
            try BGTaskScheduler.shared.submit(request)
            return nil
        } catch let error as BGTaskScheduler.Error where error.code == .unavailable {
            #if targetEnvironment(simulator)
            return "BGTaskScheduler is unavailable on the iOS Simulator · test on an iPhone"
            #else
            return "Background App Refresh is turned off in Settings"
            #endif
        } catch {
            return error.localizedDescription
        }
    }

    func cancel() {
        BGTaskScheduler.shared.cancel(taskRequestWithIdentifier: Self.identifier)
    }

    private func handle(_ task: BGAppRefreshTask) {
        _ = schedule()
        let operation = IosEntryPointsKt.runBackgroundSync { report in
            task.setTaskCompleted(success: report.isSuccess)
        }
        task.expirationHandler = {
            operation.cancel()
            task.setTaskCompleted(success: false)
        }
    }
}
