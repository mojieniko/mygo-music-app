// TVCompanionSyncViews.swift
// iOS 端「同步到 Apple TV」原生伴侣中心：
// - 支持 AVFoundation 原生二维码扫描（扫描电视伴侣二维码瞬间自动握手）
// - 支持局域网 Bonjour (_mygomusic-tv._tcp) 自动发现客厅 Apple TV
// - 支持系统相机扫码打开网页伴侣后通过 mygo-music://tv-sync?url=... 一键拉起直连同步
// - 勾选同步范围（插件源码 / 会员账号登录态与配置 / 通用偏好 / 可选接力当前播放），1~2 秒局域网直传完成

#if canImport(MyGoMusicCore)
import MyGoMusicCore
#endif
import SwiftUI
#if canImport(AVFoundation) && os(iOS)
import AVFoundation
#endif
#if canImport(UIKit)
import UIKit
#endif

/// iOS 端「同步到 Apple TV」主弹窗
public struct IOSTVSyncSheet: View {
    @EnvironmentObject private var app: AppModel
    @Environment(\.dismiss) private var dismiss

    public let initialEndpointURL: String?

    @StateObject private var bonjour = TVCompanionBonjourBrowser()
    @State private var endpointInput: String = ""
    @State private var selectedDiscoveredTV: DiscoveredAppleTVCompanion? = nil
    @State private var pairingCodeInput: String = ""
    @State private var remoteStatus: TVCompanionRemoteStatus? = nil
    @State private var options = TVCompanionSyncOptions(
        includePlugins: true,
        includePluginCredentials: true,
        includeSettings: true,
        includePlaybackSession: false
    )
    @State private var isConnecting = false
    @State private var isSyncing = false
    @State private var showScanner = false
    @State private var errorMessage: String? = nil
    @State private var syncReport: TVCompanionSyncApplyReport? = nil

    public init(initialEndpointURL: String? = nil) {
        self.initialEndpointURL = initialEndpointURL
    }

    private var previewItems: [TVCompanionSyncPreviewItem] {
        TVCompanionSyncService.buildPreviewItems(from: app)
    }

    private var canStartSync: Bool {
        remoteStatus != nil
            && !isSyncing
            && (options.includePlugins || options.includePluginCredentials || options.includeSettings || options.includePlaybackSession)
    }

    public var body: some View {
        NavigationStack {
            List {
                // 1. 已连接 Apple TV 状态卡片 / 连接引导
                if let remote = remoteStatus {
                    connectedTVSection(remote: remote)
                } else {
                    connectEntrySection
                }

                // 2. 本机可同步资产概览
                localAssetsSection

                // 3. 同步内容开关（连接后置顶显示确认操作）
                if remoteStatus != nil {
                    syncScopeSection
                }

                // 4. 同步成功反馈卡片
                if let report = syncReport {
                    syncSuccessSection(report: report)
                }

                // 5. 错误提示
                if let err = errorMessage, !err.isEmpty {
                    SwiftUI.Section {
                        Label(err, systemImage: "exclamationmark.triangle.fill")
                            .font(.system(size: 13.5, weight: .medium))
                            .foregroundStyle(.orange)
                    }
                }
            }
            .navigationTitle(I18n.t("Sync to Apple TV"))
            #if os(iOS)
            .navigationBarTitleDisplayMode(.inline)
            #endif
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(I18n.t("Close")) {
                        dismiss()
                    }
                    .foregroundStyle(MyGoTheme.accent)
                }
                if remoteStatus != nil {
                    ToolbarItem(placement: .confirmationAction) {
                        Button(I18n.t("Scan")) {
                            showScanner = true
                        }
                    }
                }
            }
            .safeAreaInset(edge: .bottom) {
                if remoteStatus != nil {
                    VStack(spacing: 0) {
                        Divider()
                        Button {
                            Task { await performSync() }
                        } label: {
                            HStack(spacing: 10) {
                                if isSyncing {
                                    ProgressView()
                                        .tint(.white)
                                } else {
                                    Image(systemName: "arrow.triangle.2.circlepath.circle.fill")
                                        .font(.system(size: 18, weight: .semibold))
                                }
                                Text(isSyncing ? I18n.t("Syncing to Apple TV…") : I18n.t("Sync Now to Apple TV"))
                                    .font(.system(size: 16, weight: .bold))
                            }
                            .foregroundStyle(.white)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 14)
                            .background(
                                RoundedRectangle(cornerRadius: 16, style: .continuous)
                                    .fill(canStartSync ? MyGoTheme.accent : Color.gray.opacity(0.45))
                            )
                        }
                        .buttonStyle(.plain)
                        .disabled(!canStartSync)
                        .padding(.horizontal, 20)
                        .padding(.vertical, 12)
                    }
                    .background(.ultraThinMaterial)
                }
            }
            #if os(iOS)
            .fullScreenCover(isPresented: $showScanner) {
                IOSQRCodeScannerView(
                    onScanned: { code in
                        showScanner = false
                        Task { await connect(rawInput: code) }
                    },
                    onCancel: {
                        showScanner = false
                    }
                )
            }
            #endif
            .alert(
                selectedDiscoveredTV?.name ?? "Apple TV",
                isPresented: Binding(
                    get: { selectedDiscoveredTV != nil },
                    set: { if !$0 { selectedDiscoveredTV = nil } }
                )
            ) {
                TextField(I18n.t("Pairing Code"), text: $pairingCodeInput)
                    #if os(iOS)
                    .textInputAutocapitalization(.never)
                    #endif
                    .autocorrectionDisabled()
                Button(I18n.t("Connect")) {
                    guard let tv = selectedDiscoveredTV else { return }
                    let token = pairingCodeInput.trimmingCharacters(in: .whitespacesAndNewlines)
                    selectedDiscoveredTV = nil
                    pairingCodeInput = ""
                    guard !token.isEmpty else { return }
                    Task {
                        await connect(rawInput: "http://\(tv.host):\(tv.port)/\(token)")
                    }
                }
                Button(I18n.t("Cancel"), role: .cancel) {
                    selectedDiscoveredTV = nil
                    pairingCodeInput = ""
                }
            } message: {
                Text(I18n.t("Enter 8-char Pairing Code"))
            }
            .onAppear {
                bonjour.start()
                if let initial = initialEndpointURL, !initial.isEmpty, remoteStatus == nil {
                    endpointInput = initial
                    Task { await connect(rawInput: initial) }
                }
            }
            .onDisappear {
                bonjour.stop()
            }
        }
    }

    // MARK: - 连接入口区块（扫码主按钮 + 局域网自动发现 + 手动输入）

    @ViewBuilder
    private var connectEntrySection: some View {
        SwiftUI.Section {
            VStack(spacing: 14) {
                ZStack {
                    Circle()
                        .fill(MyGoTheme.accent.opacity(0.14))
                        .frame(width: 66, height: 66)
                    Image(systemName: "appletv.fill")
                        .font(.system(size: 30, weight: .semibold))
                        .foregroundStyle(MyGoTheme.accent)
                }

                Text(I18n.t("Sync to Apple TV Subtitle"))
                    .font(.system(size: 13.5, weight: .medium))
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)

                #if os(iOS)
                Button {
                    showScanner = true
                } label: {
                    HStack(spacing: 8) {
                        Image(systemName: "qrcode.viewfinder")
                            .font(.system(size: 17, weight: .semibold))
                        Text(I18n.t("Scan Apple TV QR Code"))
                            .font(.system(size: 15.5, weight: .bold))
                    }
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 13)
                    .background(
                        RoundedRectangle(cornerRadius: 14, style: .continuous)
                            .fill(MyGoTheme.accent)
                    )
                }
                .buttonStyle(.plain)
                #endif
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 8)
        }

        // 局域网自动发现客厅 Apple TV（Bonjour）
        SwiftUI.Section {
            if bonjour.discoveredDevices.isEmpty {
                HStack(spacing: 10) {
                    ProgressView()
                        .scaleEffect(0.85)
                    Text(I18n.t("Searching on Wi-Fi…"))
                        .font(.system(size: 13.5))
                        .foregroundStyle(.secondary)
                }
            } else {
                ForEach(bonjour.discoveredDevices) { tv in
                    Button {
                        pairingCodeInput = ""
                        selectedDiscoveredTV = tv
                    } label: {
                        HStack(spacing: 12) {
                            Image(systemName: "appletv.fill")
                                .font(.system(size: 20))
                                .foregroundStyle(MyGoTheme.accent)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(tv.name)
                                    .font(.system(size: 15, weight: .semibold))
                                    .foregroundStyle(.primary)
                                Text(verbatim: "\(tv.host):\(tv.port)")
                                    .font(.system(size: 12, design: .monospaced))
                                    .foregroundStyle(.secondary)
                            }
                            Spacer()
                            Text(I18n.t("Connect"))
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(MyGoTheme.accent)
                        }
                    }
                }
            }
        } header: {
            Text(I18n.t("Nearby Apple TV"))
        }

        // 手动输入伴侣地址
        SwiftUI.Section(I18n.t("Manual Connection")) {
            TextField(I18n.t("Enter TV Companion URL or Pairing Code"), text: $endpointInput)
                #if os(iOS)
                .textInputAutocapitalization(.never)
                .keyboardType(.URL)
                #endif
                .autocorrectionDisabled()
                .font(.system(size: 14, design: .monospaced))

            Button {
                Task { await connect(rawInput: endpointInput) }
            } label: {
                HStack {
                    if isConnecting {
                        ProgressView()
                            .scaleEffect(0.85)
                    }
                    Text(I18n.t("Connect"))
                        .font(.system(size: 15, weight: .semibold))
                }
            }
            .disabled(isConnecting || endpointInput.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
        }
    }

    // MARK: - 已连接电视信息卡片

    private func connectedTVSection(remote: TVCompanionRemoteStatus) -> some View {
        SwiftUI.Section {
            HStack(spacing: 14) {
                ZStack {
                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                        .fill(Color.green.opacity(0.16))
                        .frame(width: 46, height: 46)
                    Image(systemName: "appletv.fill")
                        .font(.system(size: 22, weight: .semibold))
                        .foregroundStyle(.green)
                }
                VStack(alignment: .leading, spacing: 3) {
                    HStack(spacing: 6) {
                        Text(remote.deviceName)
                            .font(.system(size: 16, weight: .bold))
                        Text(I18n.t("Connected to Apple TV"))
                            .font(.system(size: 11, weight: .semibold))
                            .foregroundStyle(.green)
                            .padding(.horizontal, 7)
                            .padding(.vertical, 2)
                            .background(Capsule().fill(Color.green.opacity(0.15)))
                    }
                    Text(remote.endpointURL)
                        .font(.system(size: 11.5, design: .monospaced))
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                    if !remote.activeSourceName.isEmpty {
                        Text("\(I18n.t("Source")): \(remote.activeSourceName)")
                            .font(.system(size: 12))
                            .foregroundStyle(.secondary)
                    }
                }
                Spacer()
                Button(I18n.t("Switch")) {
                    remoteStatus = nil
                    syncReport = nil
                    errorMessage = nil
                }
                .font(.system(size: 13, weight: .semibold))
            }
            .padding(.vertical, 4)
        }
    }

    // MARK: - 本机待同步资产预览

    private var localAssetsSection: some View {
        SwiftUI.Section(I18n.t("Local Assets Ready")) {
            if previewItems.isEmpty {
                Text(I18n.t("No plugins installed on iPhone yet"))
                    .font(.system(size: 13.5))
                    .foregroundStyle(.secondary)
            } else {
                ForEach(previewItems) { item in
                    HStack(spacing: 12) {
                        Image(systemName: "puzzlepiece.extension.fill")
                            .font(.system(size: 16))
                            .foregroundStyle(item.isEnabled ? MyGoTheme.accent : .secondary)
                        VStack(alignment: .leading, spacing: 2) {
                            HStack(spacing: 6) {
                                Text(item.name)
                                    .font(.system(size: 14.5, weight: .semibold))
                                if !item.version.isEmpty {
                                    Text("v\(item.version)")
                                        .font(.system(size: 11.5))
                                        .foregroundStyle(.secondary)
                                }
                            }
                            if let acc = item.accountName, !acc.isEmpty {
                                Text("\(I18n.t("Signed in as")) \(acc)")
                                    .font(.system(size: 12))
                                    .foregroundStyle(.green)
                            } else {
                                Text(item.id)
                                    .font(.system(size: 11.5, design: .monospaced))
                                    .foregroundStyle(.secondary)
                            }
                        }
                        Spacer()
                        if item.accountName != nil {
                            Image(systemName: "checkmark.seal.fill")
                                .foregroundStyle(.green)
                                .font(.system(size: 15))
                        }
                    }
                }
            }
        }
    }

    // MARK: - 同步内容勾选项

    private var syncScopeSection: some View {
        SwiftUI.Section(I18n.t("Sync Scope")) {
            Toggle(isOn: $options.includePlugins) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(I18n.t("Sync Installed Plugins"))
                    Text(I18n.t("Sync Installed Plugins Subtitle"))
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }

            Toggle(isOn: $options.includePluginCredentials) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(I18n.t("Sync Accounts & Plugin Settings"))
                    Text(I18n.t("Sync Accounts & Plugin Settings Subtitle"))
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }

            Toggle(isOn: $options.includeSettings) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(I18n.t("Sync Playback Preferences"))
                    Text(I18n.t("Sync Playback Preferences Subtitle"))
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }

            if app.player.currentTrack != nil {
                Toggle(isOn: $options.includePlaybackSession) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(I18n.t("Handoff Now Playing Queue"))
                        Text(I18n.t("Handoff Now Playing Queue Subtitle"))
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
            }
        }
    }

    private func syncSuccessSection(report: TVCompanionSyncApplyReport) -> some View {
        SwiftUI.Section {
            HStack(spacing: 12) {
                Image(systemName: "checkmark.circle.fill")
                    .font(.system(size: 24))
                    .foregroundStyle(.green)
                VStack(alignment: .leading, spacing: 3) {
                    Text(I18n.t("Sync Complete"))
                        .font(.system(size: 15, weight: .bold))
                        .foregroundStyle(.green)
                    Text(String(
                        format: I18n.t("Synced %d plugins and %d accounts to Apple TV"),
                        report.syncedPluginIDs.count,
                        report.syncedCredentialIDs.count
                    ))
                    .font(.system(size: 13))
                    .foregroundStyle(.secondary)
                }
            }
            .padding(.vertical, 4)
        }
    }

    // MARK: - 网络握手与直传同步执行

    private func connect(rawInput: String) async {
        errorMessage = nil
        syncReport = nil
        guard let normalized = TVCompanionSyncService.extractCompanionEndpoint(from: rawInput) else {
            errorMessage = TVCompanionSyncError.invalidEndpointURL.localizedDescription
            return
        }
        endpointInput = normalized
        isConnecting = true
        defer { isConnecting = false }
        do {
            let status = try await TVCompanionSyncClient.fetchStatus(endpoint: normalized)
            remoteStatus = status
            MyGoHaptics.notify(.success)
        } catch {
            errorMessage = error.localizedDescription
            MyGoHaptics.notify(.error)
        }
    }

    private func performSync() async {
        guard let remote = remoteStatus else { return }
        errorMessage = nil
        isSyncing = true
        defer { isSyncing = false }
        do {
            let payload = try TVCompanionSyncService.buildPayload(from: app, options: options)
            let report = try await TVCompanionSyncClient.pushSyncPayload(payload, to: remote.endpointURL)
            syncReport = report
            MyGoHaptics.notify(.success)
            app.showToast(String(
                format: I18n.t("Synced %d plugins and %d accounts to Apple TV"),
                report.syncedPluginIDs.count,
                report.syncedCredentialIDs.count
            ))
        } catch {
            errorMessage = error.localizedDescription
            MyGoHaptics.notify(.error)
        }
    }
}

// MARK: - iOS 原生二维码扫描器（AVFoundation 轻量无外部依赖）

#if os(iOS) && canImport(AVFoundation)
private struct IOSQRCodeScannerView: View {
    let onScanned: (String) -> Void
    let onCancel: () -> Void

    @Environment(\.scenePhase) private var scenePhase
    @State private var authStatus: AVAuthorizationStatus = AVCaptureDevice.authorizationStatus(for: .video)
    @State private var torchOn = false
    @State private var cameraUnavailable = false

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()

            if authStatus == .authorized && !cameraUnavailable {
                IOSQRCameraPreviewRepresentable(
                    torchOn: torchOn,
                    onCode: { code in
                        MyGoHaptics.notify(.success)
                        onScanned(code)
                    },
                    onUnavailable: {
                        cameraUnavailable = true
                    }
                )
                .ignoresSafeArea()

                // 居中取景框镂空暗化遮罩（提升高亮 4K 电视屏前二维码辨识度）
                QRScannerCutoutMask(cutoutSize: 256, cornerRadius: 24)
                    .fill(Color.black.opacity(0.52), style: FillStyle(eoFill: true))
                    .ignoresSafeArea()
                    .allowsHitTesting(false)

                // 居中扫描框与顶部操作栏（严格满足 Apple iOS HIG 44×44pt 触控热区）
                VStack {
                    HStack {
                        Button {
                            MyGoHaptics.impact(.light)
                            onCancel()
                        } label: {
                            Image(systemName: "xmark")
                                .font(.system(size: 18, weight: .bold))
                                .foregroundStyle(.white)
                                .frame(width: 44, height: 44)
                                .background(Circle().fill(Color.black.opacity(0.55)))
                        }
                        .accessibilityLabel(I18n.t("Close"))
                        Spacer()
                        Button {
                            MyGoHaptics.impact(.light)
                            torchOn.toggle()
                        } label: {
                            Image(systemName: torchOn ? "flashlight.on.fill" : "flashlight.off.fill")
                                .font(.system(size: 18, weight: .semibold))
                                .foregroundStyle(torchOn ? .yellow : .white)
                                .frame(width: 44, height: 44)
                                .background(Circle().fill(Color.black.opacity(0.55)))
                        }
                        .accessibilityLabel(I18n.t("Toggle Flashlight"))
                    }
                    .padding(.horizontal, 22)
                    .padding(.top, 16)

                    Spacer()

                    RoundedRectangle(cornerRadius: 24, style: .continuous)
                        .strokeBorder(Color.white.opacity(0.90), lineWidth: 3)
                        .frame(width: 256, height: 256)
                        .shadow(color: MyGoTheme.accent.opacity(0.45), radius: 16)

                    Text(I18n.t("Point camera at the QR code on Apple TV Settings -> Phone Companion"))
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(.white.opacity(0.92))
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 28)
                        .padding(.vertical, 12)
                        .background(Capsule().fill(Color.black.opacity(0.58)))
                        .padding(.top, 26)

                    Spacer()
                }
            } else if cameraUnavailable {
                VStack(spacing: 18) {
                    Image(systemName: "camera.badge.ellipsis")
                        .font(.system(size: 52, weight: .light))
                        .foregroundStyle(.white.opacity(0.82))
                    Text(I18n.t("Camera is unavailable on this device. Please return and enter the Apple TV address manually."))
                        .font(.system(size: 15, weight: .medium))
                        .foregroundStyle(.white.opacity(0.88))
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 32)
                    Button(I18n.t("Back to Manual Input")) {
                        MyGoHaptics.impact(.light)
                        onCancel()
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(MyGoTheme.accent)
                    .controlSize(.large)
                }
            } else {
                VStack(spacing: 18) {
                    Image(systemName: "camera.viewfinder")
                        .font(.system(size: 52, weight: .light))
                        .foregroundStyle(.white.opacity(0.8))
                    Text(I18n.t("Camera permission is required to scan Apple TV QR code"))
                        .font(.system(size: 15, weight: .medium))
                        .foregroundStyle(.white.opacity(0.88))
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 32)
                    HStack(spacing: 14) {
                        Button(I18n.t("Cancel")) {
                            onCancel()
                        }
                        .buttonStyle(.bordered)
                        .tint(.white)

                        Button(I18n.t("Open Settings")) {
                            if let url = URL(string: UIApplication.openSettingsURLString) {
                                UIApplication.shared.open(url)
                            }
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(MyGoTheme.accent)
                    }
                }
            }
        }
        .task {
            if authStatus == .notDetermined {
                let granted = await AVCaptureDevice.requestAccess(for: .video)
                authStatus = granted ? .authorized : .denied
            }
        }
        .onChange(of: scenePhase) { newPhase in
            if newPhase == .active {
                authStatus = AVCaptureDevice.authorizationStatus(for: .video)
            }
        }
    }
}

private struct QRScannerCutoutMask: Shape {
    let cutoutSize: CGFloat
    let cornerRadius: CGFloat

    func path(in rect: CGRect) -> Path {
        var path = Path()
        path.addRect(rect)
        let cutoutRect = CGRect(
            x: (rect.width - cutoutSize) / 2,
            y: (rect.height - cutoutSize) / 2,
            width: cutoutSize,
            height: cutoutSize
        )
        path.addRoundedRect(in: cutoutRect, cornerSize: CGSize(width: cornerRadius, height: cornerRadius))
        return path
    }
}

private struct IOSQRCameraPreviewRepresentable: UIViewControllerRepresentable {
    let torchOn: Bool
    let onCode: (String) -> Void
    let onUnavailable: () -> Void

    func makeUIViewController(context: Context) -> IOSQRCameraViewController {
        let vc = IOSQRCameraViewController()
        vc.onCode = onCode
        vc.onUnavailable = onUnavailable
        return vc
    }

    func updateUIViewController(_ uiViewController: IOSQRCameraViewController, context: Context) {
        uiViewController.setTorch(enabled: torchOn)
    }
}

private final class IOSQRCameraViewController: UIViewController, AVCaptureMetadataOutputObjectsDelegate {
    var onCode: ((String) -> Void)?
    var onUnavailable: (() -> Void)?
    private let session = AVCaptureSession()
    private var previewLayer: AVCaptureVideoPreviewLayer?
    private var didDeliver = false
    private var isConfigured = false
    private let sessionQueue = DispatchQueue(label: "MyGoMusic.QRScanner.session")

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .black
        configureSession()
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        previewLayer?.frame = view.bounds
        syncPreviewOrientation()
    }

    private func syncPreviewOrientation() {
        guard let connection = previewLayer?.connection,
              let interfaceOrientation = view.window?.windowScene?.interfaceOrientation else { return }
        if #available(iOS 17.0, *) {
            let angle: CGFloat
            switch interfaceOrientation {
            case .portrait: angle = 90
            case .landscapeRight: angle = 0
            case .landscapeLeft: angle = 180
            case .portraitUpsideDown: angle = 270
            default: angle = 90
            }
            if connection.isVideoRotationAngleSupported(angle) {
                connection.videoRotationAngle = angle
            }
        } else if connection.isVideoOrientationSupported {
            switch interfaceOrientation {
            case .portrait: connection.videoOrientation = .portrait
            case .landscapeRight: connection.videoOrientation = .landscapeRight
            case .landscapeLeft: connection.videoOrientation = .landscapeLeft
            case .portraitUpsideDown: connection.videoOrientation = .portraitUpsideDown
            default: break
            }
        }
    }

    override func viewWillAppear(_ animated: Bool) {
        super.viewWillAppear(animated)
        didDeliver = false
        guard isConfigured else { return }
        sessionQueue.async { [weak self] in
            guard let self, !self.session.isRunning else { return }
            self.session.startRunning()
        }
    }

    override func viewWillDisappear(_ animated: Bool) {
        super.viewWillDisappear(animated)
        setTorch(enabled: false)
        guard isConfigured else { return }
        sessionQueue.async { [weak self] in
            guard let self, self.session.isRunning else { return }
            self.session.stopRunning()
        }
    }

    func setTorch(enabled: Bool) {
        guard let device = AVCaptureDevice.default(for: .video), device.hasTorch else { return }
        let target: AVCaptureDevice.TorchMode = enabled ? .on : .off
        guard device.torchMode != target, device.isTorchModeSupported(target) else { return }
        do {
            try device.lockForConfiguration()
            defer { device.unlockForConfiguration() }
            device.torchMode = target
        } catch {
            // 硬件被系统占用或权限切换中时安全跳过，避免未持锁调用 unlockForConfiguration 崩溃
        }
    }

    private func configureSession() {
        let layer = AVCaptureVideoPreviewLayer(session: session)
        layer.videoGravity = .resizeAspectFill
        layer.frame = view.bounds
        view.layer.addSublayer(layer)
        previewLayer = layer

        sessionQueue.async { [weak self] in
            guard let self else { return }
            guard let device = AVCaptureDevice.default(for: .video),
                  let input = try? AVCaptureDeviceInput(device: device),
                  self.session.canAddInput(input) else {
                DispatchQueue.main.async { [weak self] in
                    self?.onUnavailable?()
                }
                return
            }
            self.session.beginConfiguration()
            self.session.addInput(input)

            let output = AVCaptureMetadataOutput()
            guard self.session.canAddOutput(output) else {
                self.session.commitConfiguration()
                DispatchQueue.main.async { [weak self] in
                    self?.onUnavailable?()
                }
                return
            }
            self.session.addOutput(output)
            output.setMetadataObjectsDelegate(self, queue: .main)
            if output.availableMetadataObjectTypes.contains(.qr) {
                output.metadataObjectTypes = [.qr]
            }
            self.session.commitConfiguration()
            self.isConfigured = true
            self.session.startRunning()
            DispatchQueue.main.async { [weak self] in
                self?.syncPreviewOrientation()
            }
        }
    }

    func metadataOutput(
        _ output: AVCaptureMetadataOutput,
        didOutput metadataObjects: [AVMetadataObject],
        from connection: AVCaptureConnection
    ) {
        guard !didDeliver,
              let first = metadataObjects.first as? AVMetadataMachineReadableCodeObject,
              let value = first.stringValue,
              !value.isEmpty else {
            return
        }
        didDeliver = true
        sessionQueue.async { [weak self] in
            self?.session.stopRunning()
        }
        onCode?(value)
    }
}
#endif
