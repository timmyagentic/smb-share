import AppKit
import SwiftUI
import CoreImage
import SystemConfiguration

enum Check: Equatable {
    case checking, creating, failed(String)
    case inspected(exists: Bool, listening: Bool)

    static func run(_ apply: Bool) -> Check {
        guard let script = Bundle.main.url(forResource: "setup", withExtension: "zsh") else {
            return .failed("脚本缺失，请重新下载。")
        }
        let process = Process()
        process.executableURL = URL(fileURLWithPath: "/bin/zsh")
        process.arguments = ["-f", script.path, apply ? "--assistant" : "--status"]
        process.environment = ["HOME": NSHomeDirectory(), "LANG": "en_US.UTF-8", "PATH": "/usr/bin:/bin:/usr/sbin:/sbin"]
        let output = Pipe()
        process.standardOutput = output
        process.standardError = output
        do { try process.run() } catch { return .failed("启动失败，请用系统设置。") }
        let data = output.fileHandleForReading.readDataToEndOfFile()
        process.waitUntilExit()
        let message = String(decoding: data, as: UTF8.self).trimmingCharacters(in: .whitespacesAndNewlines)
        if process.terminationStatus != 0 {
            return .failed(message.isEmpty ? "检查失败，请查看共享设置。" : message)
        }
        switch message {
        case "existing on": return .inspected(exists: true, listening: true)
        case "existing off": return .inspected(exists: true, listening: false)
        case "new on": return .inspected(exists: false, listening: true)
        case "new off": return .inspected(exists: false, listening: false)
        default: return .failed("状态未知，请刷新。")
        }
    }
    var busy: Bool { self == .checking || self == .creating }
    var exists: Bool {
        if case let .inspected(exists, _) = self { return exists }
        return false
    }
    var listening: Bool {
        if case let .inspected(_, listening) = self { return listening }
        return false
    }
}

enum Pairing {
    static func privateAddress() -> String? {
        guard let store = SCDynamicStoreCreate(nil, "SMB Share Setup" as CFString, nil, nil),
              let global = SCDynamicStoreCopyValue(store, "State:/Network/Global/IPv4" as CFString) as? [String:Any],
              let name = global["PrimaryInterface"] as? String,
              let network = SCDynamicStoreCopyValue(store, "State:/Network/Interface/\(name)/IPv4" as CFString) as? [String:Any],
              let addresses = network["Addresses"] as? [String] else { return nil }
        return addresses.first { ip in
            let parts = ip.split(separator: ".").compactMap { UInt8($0) }
            guard parts.count == 4 else { return false }
            return parts[0] == 10 || (parts[0] == 192 && parts[1] == 168) ||
                (parts[0] == 172 && (16...31).contains(parts[1]))
        }
    }
    static func code(host: String, account: String) -> String {
        var url = URLComponents()
        url.scheme = "smbshare"
        url.host = "setup"
        url.queryItems = [URLQueryItem(name:"host",value:host),URLQueryItem(name:"user",value:account),
                          URLQueryItem(name:"share",value:"PhoneInbox")]
        return url.string ?? ""
    }
    static func image(_ text: String) -> NSImage? {
        guard !text.isEmpty, let filter = CIFilter(name: "CIQRCodeGenerator") else { return nil }
        filter.setValue(Data(text.utf8), forKey: "inputMessage")
        filter.setValue("M", forKey: "inputCorrectionLevel")
        guard let qr = filter.outputImage?.transformed(by: CGAffineTransform(scaleX: 8, y: 8)),
              let cg = CIContext().createCGImage(qr, from: qr.extent) else { return nil }
        return NSImage(cgImage: cg, size: .zero)
    }
}

struct SetupView: View {
    @State private var state: Check = .checking
    @State private var showCode = false
    @State private var settingsFailed = false
    @State private var address: String?
    @Environment(\.scenePhase) var phase
    let preview: Bool
    let account: String
    init(preview: Bool = false) {
        self.preview = preview
        account = preview ? "studio" : NSUserName()
        if preview { _state = State(initialValue: .inspected(exists: false, listening: false)) }
    }
    private func run(_ apply: Bool = false) {
        state = apply ? .creating : .checking
        Task {
            let result = await Task.detached { Check.run(apply) }.value
            address = Pairing.privateAddress()
            state = result
        }
    }
    private func settings() {
        guard let url = URL(string:"x-apple.systempreferences:com.apple.Sharing-Settings.extension") else { return }
        settingsFailed = !NSWorkspace.shared.open(url)
    }
    private let green = Color(red:0.08,green:0.39,blue:0.30)
    private func row(_ icon:String, _ title:String, _ value:String) -> some View {
        HStack(spacing:12) {
            Image(systemName:icon).frame(width:26).font(.system(size:17,weight:.medium))
                .foregroundStyle(.tint)
            Text(title).foregroundStyle(.secondary)
            Spacer(minLength:10)
            Text(value).fontWeight(.medium).textSelection(.enabled)
                .multilineTextAlignment(.trailing).lineLimit(2)
        }.padding(.vertical,4)
    }

    var body: some View {
        VStack(alignment:.leading,spacing:18) {
            HStack(spacing:14) {
                Image(systemName:"desktopcomputer.and.arrow.down").font(.system(size:29))
                    .foregroundStyle(.white).frame(width:54,height:54)
                    .background(green,in:RoundedRectangle(cornerRadius:14))
                VStack(alignment:.leading,spacing:3) {
                    Text("Mac 收件箱").font(.title.bold())
                    Text("SMB Share").foregroundStyle(.secondary)
                }
                Spacer()
                if !state.busy {
                    Button { run() } label: { Image(systemName:"arrow.clockwise") }
                        .help("刷新").accessibilityLabel("刷新")
                }
            }
            if state.busy {
                HStack { ProgressView().controlSize(.small); Text(state == .creating ? "创建中…" : "检查中…") }
                    .frame(maxWidth:.infinity,minHeight:160)
            } else if case let .failed(reason) = state {
                Label("检查失败",systemImage:"exclamationmark.triangle").font(.headline)
                Text(reason).fixedSize(horizontal:false,vertical:true)
            } else {
                VStack(spacing:10) {
                    row("folder",state.exists ? "已共享" : "新建共享","~/PhoneInbox")
                    Divider()
                    row("person","Mac 账户",account)
                    Divider()
                    row("network","SMB 服务",state.listening ? "可用" : "未检测到")
                }
                .padding(16).background(.background,in:RoundedRectangle(cornerRadius:14))
                Text(state.exists ? "可读写 · 访客已关闭" : "禁用访客 · 创建时可能需要管理员授权")
                    .foregroundStyle(.secondary).fixedSize(horizontal:false,vertical:true)
                if state.exists && state.listening {
                    HStack(spacing:12) {
                        Button("打开文件夹") {
                            NSWorkspace.shared.open(URL(fileURLWithPath:NSHomeDirectory()).appendingPathComponent("PhoneInbox"))
                        }
                        if address != nil {
                            Button("配置码") { showCode = true }.buttonStyle(.borderedProminent)
                        }
                    }
                }
            }
            if !state.busy {
                if !state.listening || settingsFailed {
                    Text("系统设置 → 通用 → 共享 → 文件共享").font(.callout)
                }
                DisclosureGroup("连接与停用") {
                    VStack(alignment:.leading,spacing:7) {
                        Text("文件共享 → ⓘ → 选项 → 启用 SMB，勾选账户。")
                        Text("手机连同一网络，选择 Mac，登录后选 PhoneInbox。")
                        Text("助手可直接退出。停用时移除共享，保留文件。")
                    }.font(.callout).foregroundStyle(.secondary).padding(.top,6)
                        .frame(maxWidth:.infinity,alignment:.leading)
                }
            }
            Divider()
            HStack {
                Button("共享设置") { settings() }
                Spacer()
                Button("退出") { NSApplication.shared.terminate(nil) }
                if case .inspected(false, _) = state {
                    Button("创建") { run(true) }.buttonStyle(.borderedProminent)
                }
            }.disabled(state.busy)
        }
        .padding(24).frame(width:444)
        .tint(green)
        .onAppear { if !preview { run() } }
        .onChange(of:phase) { newPhase in
            if newPhase == .active && !state.busy && !preview && !showCode { run() }
        }
        .sheet(isPresented:$showCode) {
            if let ip = address {
                VStack(spacing:12) {
                    Text("手机扫码").font(.title2.bold())
                    Text("含地址、账户和共享名。无密码，请勿转发。").foregroundStyle(.secondary)
                    if let qr = Pairing.image(Pairing.code(host:ip,account:account)) {
                        Image(nsImage:qr).interpolation(.none).resizable().frame(width:208,height:208)
                            .padding(24).background(Color.white)
                    }
                    Text("\(ip)   ·   \(account)   ·   PhoneInbox").textSelection(.enabled)
                    Text("无法扫码？在手机上选 Mac 登录。")
                        .font(.callout).foregroundStyle(.secondary)
                    Button("关闭") { showCode=false }.keyboardShortcut(.cancelAction)
                }.padding(24)
            }
        }
    }
}

final class AppDelegate: NSObject, NSApplicationDelegate {
    func applicationShouldTerminateAfterLastWindowClosed(_ sender:NSApplication) -> Bool { true }
}

@main struct Setup: App {
    @NSApplicationDelegateAdaptor(AppDelegate.self) var delegate
    var body: some Scene {
        Window("SMB Share",id:"setup") {
            SetupView()
        }.windowResizability(.contentSize)
    }
}
