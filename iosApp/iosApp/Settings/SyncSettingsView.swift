import Shared
import SwiftUI

/// Native SwiftUI Sync & Settings screen. Same shared ViewModel and state as Android's native
/// Jetpack Compose screen; platform conventions (inset grouped Form, system Settings deep link) are iOS-native.
struct SyncSettingsView: View {
    @StateObject private var model = SyncSettingsModel()
    @State private var serverDraft = ""
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.openURL) private var openURL

    var body: some View {
        Form {
            statusSection
            serverSection
            backgroundSection
            securitySection
            Section("Preferences") {
                Picker("Home currency", selection: Binding(get: { model.state.homeCurrencyCode }, set: model.setHomeCurrency)) {
                    ForEach(model.state.currencyOptions, id: \.code) { option in
                        Text(option.label).tag(option.code)
                    }
                }
            }
            activitySection
        }
        .navigationTitle("Sync & Settings")
        .navigationBarTitleDisplayMode(.large)
        .onAppear {
            serverDraft = model.state.serverUrl
            model.refresh()
        }
        // The first emission from the shared ViewModel can arrive after onAppear.
        .onChange(of: model.state.serverUrl) { url in
            serverDraft = url
        }
        .onChange(of: scenePhase) { phase in
            if phase == .active { model.refresh() }
        }
        .overlay(alignment: .bottom) { messageBanner }
        .accessibilityIdentifier("settings_screen")
    }

    private var statusSection: some View {
        Section("Sync") {
            HStack(spacing: 12) {
                Image(systemName: statusSymbol)
                    .font(.title2)
                    .foregroundStyle(color(for: model.state.statusTone))
                VStack(alignment: .leading, spacing: 2) {
                    Text(model.state.statusTitle).font(.headline).accessibilityIdentifier("sync_status_title")
                    Text(model.state.statusDetail).font(.subheadline).foregroundStyle(.secondary)
                }
            }
            LabeledContent("Pending changes", value: "\(model.state.pendingChanges)")
            Button {
                model.syncNow()
            } label: {
                HStack {
                    Text("Sync now")
                    if model.state.isSyncing {
                        Spacer()
                        ProgressView()
                    }
                }
            }
            .disabled(model.state.isSyncing)
            .accessibilityIdentifier("action_sync_now")
        }
    }

    private var serverSection: some View {
        Section {
            TextField("http://127.0.0.1:8080", text: $serverDraft)
                .keyboardType(.URL)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .onSubmit { model.updateServerUrl(serverDraft) }
            if serverDraft.trimmingCharacters(in: .whitespaces) != model.state.serverUrl {
                Button("Save server") { model.updateServerUrl(serverDraft) }
            }
            LabeledContent("This device", value: model.state.deviceId)
        } header: {
            Text("Server")
        } footer: {
            Text("The Simulator reaches the Mac's localhost directly. On an iPhone use the Mac's LAN address.")
        }
    }

    private var backgroundSection: some View {
        Section {
            Toggle("Sync in the background", isOn: Binding(get: { model.state.backgroundSyncEnabled }, set: model.setBackgroundSync))
            Text(model.state.backgroundSyncDetail)
                .font(.footnote)
                .foregroundStyle(.secondary)
        } header: {
            Text("Background sync")
        }
    }

    private var securitySection: some View {
        Section {
            Toggle("Require \(model.state.biometricMethod)", isOn: Binding(get: { model.state.biometricLockEnabled }, set: model.setBiometricLock))
                .disabled(!model.state.biometricAvailable && !model.state.biometricLockEnabled)
                .accessibilityIdentifier("switch_biometric_lock")
            if let detail = model.state.biometricDetail {
                Text(detail).font(.footnote).foregroundStyle(.secondary)
                Button("Open Settings") {
                    if let url = URL(string: UIApplication.openSettingsURLString) { openURL(url) }
                }
            }
        } header: {
            Text("Security")
        }
    }

    private var activitySection: some View {
        Section {
            if model.state.activity.isEmpty {
                Text("No sync activity yet.").foregroundStyle(.secondary)
            }
            ForEach(model.state.activity, id: \.id) { item in
                HStack(alignment: .top, spacing: 10) {
                    Circle().fill(color(for: item.tone)).frame(width: 8, height: 8).padding(.top, 6)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(item.message).font(.subheadline)
                        Text(item.timeLabel).font(.caption).foregroundStyle(.secondary)
                    }
                }
            }
        } header: {
            HStack {
                Text("Sync activity")
                Spacer()
                if !model.state.activity.isEmpty {
                    Button("Clear", action: model.clearActivity).font(.caption)
                }
            }
        }
    }

    @ViewBuilder
    private var messageBanner: some View {
        if let message = model.state.message {
            Text(message)
                .font(.subheadline)
                .padding(.horizontal, 16)
                .padding(.vertical, 10)
                .background(.thinMaterial, in: Capsule())
                .padding(.bottom, 24)
                .transition(.move(edge: .bottom).combined(with: .opacity))
                .task(id: message) {
                    try? await Task.sleep(nanoseconds: 2_500_000_000)
                    model.consumeMessage()
                }
        }
    }

    private var statusSymbol: String {
        switch model.state.statusTone {
        case .ok: return "checkmark.icloud"
        case .error: return "xmark.icloud"
        default: return "arrow.triangle.2.circlepath.icloud"
        }
    }

    private func color(for tone: StatusTone) -> Color {
        switch tone {
        case .ok: return .green
        case .busy: return .accentColor
        case .warning: return .orange
        default: return .red
        }
    }
}
